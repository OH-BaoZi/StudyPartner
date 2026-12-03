"""Verify persisted replay across restart and authenticated cancellation on the final build."""
from pathlib import Path
import datetime
import json
import os
import re
import secrets
import subprocess
import time
import urllib.request

root = Path(__file__).resolve().parents[1]
backend_base_url = os.environ.get('BACKEND_BASE_URL', 'http://127.0.0.1:8081').rstrip('/')
out = Path(os.environ.get('ACCEPTANCE_OUTPUT_DIR', root.parent / 'docs/evidence/p1-2026-11-10'))
config = json.loads((root / 'target/p0-database.json').read_text(encoding='utf-8-sig'))
assert re.fullmatch(r'studyhelper_p0_[a-z0-9_]+', config['database'])
accounts = json.loads((root / 'target/p0-session.json').read_text(encoding='utf-8'))
demo, blank = accounts['demo'], accounts['blank']
report = dict(startedAt=datetime.datetime.now().astimezone().isoformat(), synthetic=True, requests=[])

def save():
    (out / 'recovery-http.json').write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')

def request(path, body, actor=demo):
    req = urllib.request.Request(backend_base_url + path, json.dumps(body).encode('utf-8'),
        {'Content-Type': 'application/json', 'Authorization': 'Bearer ' + actor['token']})
    with urllib.request.urlopen(req, timeout=90) as response:
        result = json.load(response)
    report['requests'].append(dict(path=path, input=body, actor='demo' if actor is demo else 'blank', response=result))
    save()
    assert result['code'] == 200
    return result['data']

def q(value):
    return 'CONVERT(0x' + str(value).encode().hex() + ' USING utf8mb4)'

def sql(statement):
    env = os.environ.copy(); env['MYSQL_PWD'] = env['DB_PASSWORD']
    result = subprocess.run([r'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe', '--host=127.0.0.1',
        '--user=' + env.get('DB_USERNAME', 'root'), '--database=' + config['database'],
        '--default-character-set=utf8mb4', '--batch', '--raw', '--skip-column-names'],
        input=statement.encode('utf-8'), env=env, capture_output=True, check=True)
    return result.stdout.decode('utf-8').strip()

invalid_body = dict(requestId='p1-invalid-' + secrets.token_hex(6), sessionId='x' * 33, content='explain')
invalid_request = urllib.request.Request(backend_base_url + '/api/chat/send/stream', json.dumps(invalid_body).encode(),
    {'Content-Type': 'application/json', 'Authorization': 'Bearer ' + demo['token']})
with urllib.request.urlopen(invalid_request, timeout=30) as response:
    invalid_wire = response.read().decode('utf-8')
assert 'event:error' in invalid_wire and 'event:done' not in invalid_wire
invalid_error = json.loads(next(line[5:] for line in invalid_wire.splitlines() if line.startswith('data:')))
assert invalid_error['code'] == 'INVALID'
report['invalidSession'] = dict(input=invalid_body, error=invalid_error, typedErrorAndCleanClose=True)
save()

original = json.loads((out / 'http-flow.json').read_text(encoding='utf-8'))['streams'][0]
body = original['input']
count_sql = 'SELECT COUNT(*) FROM chat_history WHERE student_id=' + q(demo['id']) + ' AND session_id=' + q(body['sessionId'])
before = int(sql(count_sql))
replayed = request('/api/chat/send', body)
assert replayed['replayed'] is True
assert replayed['content'] == next(event['data']['content'] for event in original['events'] if event['type'] == 'done')
assert int(sql(count_sql)) == before
report['restartReplay'] = dict(historyBefore=before, historyAfter=int(sql(count_sql)), noExtraGeneration=True)

request_id = 'p1-final-cancel-' + secrets.token_hex(6)
body = dict(requestId=request_id, sessionId='p1-stop-' + secrets.token_hex(8),
            content='请详细讲解虚拟语气的三个时间类型，每类给出五个例句和引导问题。')
req = urllib.request.Request(backend_base_url + '/api/chat/send/stream', json.dumps(body).encode('utf-8'),
    {'Content-Type': 'application/json', 'Authorization': 'Bearer ' + demo['token']})
events, event, data = [], 'message', []
cancel_start = None
with urllib.request.urlopen(req, timeout=90) as response:
    for raw in response:
        line = raw.decode('utf-8').rstrip('\r\n')
        if not line:
            if data:
                value = json.loads('\n'.join(data))
                events.append(dict(type=event, data=value))
                if event == 'phase' and cancel_start is None:
                    foreign = request('/api/chat/requests/' + request_id + '/cancel', {}, blank)
                    assert foreign['cancelled'] is False
                    time.sleep(.3)
                    cancel_start = time.monotonic()
                    own = request('/api/chat/requests/' + request_id + '/cancel', {})
                    assert own['cancelled'] is True
            event, data = 'message', []
        elif line.startswith('event:'): event = line[6:].strip()
        elif line.startswith('data:'): data.append(line[5:].removeprefix(' '))
assert cancel_start is not None, 'No phase received; cancellation was not exercised'
report['cancellation'] = dict(input=body, events=events, cancelToCloseMs=round((time.monotonic() - cancel_start) * 1000))
status = sql("SELECT status FROM operation_request WHERE student_id=" + q(demo['id']) + " AND scope='CHAT' AND request_id=" + q(request_id))
report['cancellation']['persistedStatus'] = status
assert status == 'FAILED'
assert not any(event['type'] == 'done' for event in events)
assert request('/api/chat/requests/' + request_id + '/cancel', {})['cancelled'] is False
report['completedAt'] = datetime.datetime.now().astimezone().isoformat()
report['passed'] = True
save()
print('Final build replay, foreign cancellation rejection and active-request cleanup verified.')
