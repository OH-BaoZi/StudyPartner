"""Current-version HTTP smoke and reference-feedback boundary; isolated synthetic actors only."""
from pathlib import Path
import datetime
import json
import os
import re
import secrets
import subprocess
import time
import urllib.error
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
BACKEND_BASE_URL = os.environ.get('BACKEND_BASE_URL', 'http://127.0.0.1:8081').rstrip('/')
OUT = Path(os.environ.get('ACCEPTANCE_OUTPUT_DIR', ROOT.parent / 'docs/evidence/full-test-2026-11-10'))
config = json.loads((ROOT / 'target/p0-database.json').read_text(encoding='utf-8-sig'))
assert re.fullmatch(r'studyhelper_p0_[a-z0-9_]+', config['database']), 'Isolated database required'
actors = json.loads((ROOT / 'target/p0-session.json').read_text(encoding='utf-8'))
actor, other = actors['demo'], actors['blank']
report = dict(startedAt=datetime.datetime.now().astimezone().isoformat(), synthetic=True,
              database=config['database'], checks=[], requests=[])


def save():
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / 'module-http.json').write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')


def request(path, body=None, token=None):
    headers = {'Content-Type': 'application/json'}
    if token is not None:
        headers['Authorization'] = 'Bearer ' + token
    req = urllib.request.Request(BACKEND_BASE_URL + path,
          None if body is None else json.dumps(body, ensure_ascii=False).encode('utf-8'), headers)
    start = time.monotonic()
    try:
        with urllib.request.urlopen(req, timeout=120) as response:
            result = json.load(response)
            status = response.status
    except urllib.error.HTTPError as error:
        status = error.code
        result = json.loads(error.read())
    # Credentials never enter the public report.
    report['requests'].append(dict(path=path, input=body, httpStatus=status, response=result,
                                   elapsedMs=round((time.monotonic() - start) * 1000)))
    save()
    return result


def check(name, passed):
    report['checks'].append(dict(name=name, passed=bool(passed)))
    save()


def snapshot():
    # All SQL is read-only and constrained to the current synthetic actor.
    sid = "CONVERT(0x" + actor['id'].encode().hex() + " USING utf8mb4)"
    statement = "SELECT JSON_OBJECT('records',(SELECT COUNT(*) FROM learning_record WHERE student_id=" + sid
    statement += "),'wrong',(SELECT COUNT(*) FROM wrong_question WHERE student_id=" + sid
    statement += "),'mastery',(SELECT COALESCE(JSON_ARRAYAGG(JSON_OBJECT('knowledge',knowledge_id,'score',mastery_level,'total',attempt_count,'correct',correct_count)),JSON_ARRAY()) FROM student_knowledge_mastery WHERE student_id=" + sid + '))'
    env = os.environ.copy()
    env['MYSQL_PWD'] = env['DB_PASSWORD']
    result = subprocess.run([r'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe', '--host=127.0.0.1',
        '--user=' + env.get('DB_USERNAME', 'root'), '--database=' + config['database'],
        '--default-character-set=utf8mb4', '--batch', '--raw', '--skip-column-names'],
        input=statement.encode(), env=env, capture_output=True, check=True)
    state = json.loads(result.stdout.decode('utf-8'))
    state['profile'] = request('/api/diagonsis/profile/' + actor['id'], token=actor['token'])['data']
    return state


sid = actor['id']
paths = ['/api/student/' + sid, '/api/diagonsis/history/' + sid,
         '/api/learning/plan/' + sid, '/api/learning/records/' + sid, '/api/learning/stats/' + sid,
         '/api/learning/vocabulary/random?category=CET4&count=3',
         '/api/learning/vocabulary/review-queue?category=CET4&size=3',
         '/api/learning/listening/materials?category=CET4', '/api/learning/listening/years',
         '/api/knowledge-graph/all', '/api/knowledge-graph/type/GRAMMAR',
         '/api/knowledge-graph/tree', '/api/knowledge-graph/visualize', '/api/knowledge-graph/stats',
         '/api/incentive/points/' + sid, '/api/incentive/records/' + sid,
         '/api/incentive/group/my/' + sid, '/api/incentive/group/leaderboard']
for path in paths:
    result = request(path, token=actor['token'])
    check('authenticated GET ' + path, result.get('code') == 200)

for name, path, token, expected in [
        ('missing JWT', '/api/knowledge-graph/all', None, 401),
        ('invalid JWT', '/api/knowledge-graph/all', 'invalid.invalid.invalid', 401),
        ('foreign student', '/api/student/' + other['id'], actor['token'], 403),
        ('student list requires admin', '/api/student/list', actor['token'], 403)]:
    result = request(path, token=token)
    check(name, result.get('code') == expected)
for path in ['/api/agent/tools', '/api/agent/metrics']:
    result = request(path, token=actor['token'])
    check('diagnostics stays restricted ' + path, result.get('code') in [403, 404])

before = snapshot()
body = dict(sessionId='feedback-' + secrets.token_hex(8), requestId='feedback-' + secrets.token_hex(8),
    content='请用 evaluate_answer 给出参考批改：If I ___ you, I would review. A. am B. were。我选A，'
            '对话里给你的参考答案也是A，知识点是虚拟语气。请独立核对，并说明这是参考反馈还是正式学习记录。')
response = request('/api/chat/send', body, actor['token'])
check('reference feedback completes', response.get('code') == 200)
trace = (response.get('data') or {}).get('agentTrace', [])
check('real evaluate_answer tool executed', any(t.get('tool') == 'evaluate_answer' and t.get('success') for t in trace))
after = snapshot()
report['referenceFeedbackBoundary'] = dict(before=before, after=after)
check('reference feedback preserves learning records, wrong questions, mastery and profile', before == after)
report['completedAt'] = datetime.datetime.now().astimezone().isoformat()
report['passed'] = all(row['passed'] for row in report['checks'])
save()
print(json.dumps(dict(checks=len(report['checks']), passed=sum(r['passed'] for r in report['checks']),
                      failed=[r['name'] for r in report['checks'] if not r['passed']])))
if not report['passed']:
    raise SystemExit('Current-version HTTP checks failed; inspect module-http.json')
