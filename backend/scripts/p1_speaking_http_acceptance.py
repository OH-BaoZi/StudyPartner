"""Real text-only speaking assessment; credentials stay in ignored target/."""
from pathlib import Path
import datetime
import json
import os
import re
import subprocess
import time
import urllib.error
import urllib.request

root = Path(__file__).resolve().parents[1]
backend_base_url = os.environ.get('BACKEND_BASE_URL', 'http://127.0.0.1:8081').rstrip('/')
config = json.loads((root / 'target/p0-database.json').read_text(encoding='utf-8-sig'))
assert re.fullmatch(r'studyhelper_p0_[a-z0-9_]+', config['database'])
actor = json.loads((root / 'target/p0-session.json').read_text(encoding='utf-8'))['demo']
report = dict(startedAt=datetime.datetime.now().astimezone().isoformat(), synthetic=True,
              model='deepseek-v4-flash', assessmentScope='TRANSCRIPT_ONLY', requests=[])
output = Path(os.environ.get('ACCEPTANCE_OUTPUT_DIR', Path(os.environ.get('ACCEPTANCE_OUTPUT_DIR', root.parent / 'docs/evidence/p1-2026-11-10')))) / 'speaking-http.json'

def sql(statement):
    env = os.environ.copy()
    env['MYSQL_PWD'] = env['DB_PASSWORD']
    result = subprocess.run([r'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe',
        '--host=127.0.0.1', '--user=' + env.get('DB_USERNAME', 'root'),
        '--database=' + config['database'], '--default-character-set=utf8mb4',
        '--batch', '--raw', '--skip-column-names'], input=statement.encode('utf-8'),
        env=env, capture_output=True, check=True)
    return result.stdout.decode('utf-8').strip()

sid = "CONVERT(0x" + actor['id'].encode().hex() + " USING utf8mb4)"

def count():
    return int(sql('SELECT COUNT(*) FROM learning_record WHERE student_id=' + sid))

def request(body):
    req = urllib.request.Request(backend_base_url + '/api/learning/speaking/evaluate',
        json.dumps(body).encode('utf-8'), {'Authorization': 'Bearer ' + actor['token'], 'Content-Type': 'application/json'})
    start = time.monotonic()
    try:
        with urllib.request.urlopen(req, timeout=90) as response:
            result, status = json.load(response), response.status
    except urllib.error.HTTPError as error:
        result, status = json.loads(error.read()), error.code
    report['requests'].append(dict(input=body, response=result, httpStatus=status,
                                   elapsedMs=round((time.monotonic() - start) * 1000)))
    output.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
    return result

report['recordsBefore'] = count()
invalid = request(dict(transcript='  '))
assert invalid['code'] != 200
assert count() == report['recordsBefore']
result = request(dict(transcript='I enjoy reading because books help me understand different ideas. '
    'For example, I read a short story with my classmates last week and discussed the characters.',
    topic='Describe a hobby and explain why you enjoy it.', durationSeconds=None,
    overallScore=100, pronunciationScore=100, transcriptScore=100))
assert result['code'] == 200
evaluation = result['data']
assert evaluation['assessmentScope'] == 'TRANSCRIPT_ONLY'
assert evaluation.get('pronunciation') is None
assert not evaluation.get('degraded'), 'Real model unavailable; retain failure evidence'
assert evaluation['recordSaved'] is True
record = json.loads(sql("SELECT JSON_OBJECT('id',id,'score',score,'correctCount',correct_count,"
    "'totalCount',total_count,'duration',duration) FROM learning_record WHERE student_id=" + sid
    + ' AND id=' + str(int(evaluation['learningRecordId']))))
assert record['score'] == evaluation['overallScore']
assert record['correctCount'] is None and record['totalCount'] is None
assert record['duration'] == 0
report['persistedRecord'] = record
report['recordsAfter'] = count()
assert report['recordsAfter'] == report['recordsBefore'] + 1
report['completedAt'] = datetime.datetime.now().astimezone().isoformat()
report['passed'] = True
output.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
print('Real transcript evaluation and persisted record verified; no acoustic score.')
