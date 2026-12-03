"""Real HTTP migration checks. Use only existing synthetic accounts and the isolated P0 DB.

Requires a running backend built from the current sources and ACCEPTANCE_OUTPUT_DIR
with vision-samples/. Credentials stay in ignored target/; failures are never replaced
with manual OCR or canned model responses.
"""
from pathlib import Path
import argparse
import datetime
import hashlib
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
OUT = Path(os.environ['ACCEPTANCE_OUTPUT_DIR'])
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--output', default='api-flow.json')
parser.add_argument('--only', action='append', help='Run only these exact check names; repeat for multiple checks.')
args = parser.parse_args()
if Path(args.output).name != args.output:
    raise SystemExit('Output must be a filename inside the evidence folder.')
REPORT = OUT / args.output
if REPORT.exists():
    raise SystemExit('Evidence exists; choose a new output directory.')
CFG = json.loads((ROOT / 'target/p0-database.json').read_text(encoding='utf-8-sig'))
if not re.fullmatch(r'studyhelper_p0_[a-z0-9_]+', CFG['database']):
    raise SystemExit('Isolated acceptance database required.')
ACCOUNTS = json.loads((ROOT / 'target/p0-session.json').read_text(encoding='utf-8'))
ACTOR, OTHER = ACCOUNTS['demo'], ACCOUNTS['blank']
ROUTES = ['/api/wrong-questions/recognize', '/api/diagonsis/uploadfile',
          '/api/chat/upload', '/api/chat/upload-file', '/api/plan/verify-submission']
STEM = 'If she ___ here, she would help us.'
OPTIONS = ['A. is', 'B. were', 'C. will be', 'D. has been']
report = dict(startedAt=datetime.datetime.now().astimezone().isoformat(), synthetic=True,
              database=CFG['database'], provider='deepseek', requestedVisionModel='deepseek-flash',
              requestedChatModel='deepseek-flash',
              modelEvidence='See vision-raw.json and ocr-raw.json for actual upstream model and usage.',
              jarSha256=hashlib.sha256((ROOT / 'target/backend-0.0.1-SNAPSHOT.jar').read_bytes()).hexdigest(),
              note='Only synthetic fixtures/accounts; no manual OCR fallback. HTTP errors remain evidence.',
              textComparison='Normalize whitespace and the length of underscore blanks only; words and options must match.',
              requests=[], checks=[])
shared = {}


def save():
    REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')


def check(name, run):
    if args.only and name not in args.only:
        return
    start = time.monotonic()
    row = dict(name=name)
    report['checks'].append(row)
    try:
        run()
        row['passed'] = True
    except Exception as error:
        row.update(passed=False, errorType=type(error).__name__, message=str(error))
    row['elapsedMs'] = round((time.monotonic() - start) * 1000)
    save()
    print(name + ': ' + ('PASS' if row['passed'] else 'FAIL'), flush=True)


def require(condition, message):
    if not condition:
        raise AssertionError(message)


def canonical_text(text):
    return re.sub(r'_+', '___', ' '.join(text.split()))


def request(path, body=None, *, image=None, mime='image/png', fields=None, actor=ACTOR, ok=True):
    headers = {}
    if actor:
        headers['Authorization'] = 'Bearer ' + actor['token']
    if image is not None:
        boundary = 'dsflash' + secrets.token_hex(12)
        parts = []
        for key, value in (fields or {}).items():
            parts.append((f'--{boundary}\r\nContent-Disposition: form-data; name="{key}"\r\n\r\n{value}\r\n').encode())
        parts.append((f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="synthetic.png"\r\nContent-Type: {mime}\r\n\r\n').encode()
                     + image + f'\r\n--{boundary}--\r\n'.encode())
        payload = b''.join(parts)
        headers['Content-Type'] = 'multipart/form-data; boundary=' + boundary
    elif body is not None:
        payload = json.dumps(body, ensure_ascii=False).encode()
        headers['Content-Type'] = 'application/json'
    else:
        payload = None
    req = urllib.request.Request(BACKEND_BASE_URL + path, payload, headers)
    start = time.monotonic()
    try:
        with urllib.request.urlopen(req, timeout=180) as response:
            result, status = json.load(response), response.status
    except urllib.error.HTTPError as error:
        result, status = json.loads(error.read()), error.code
    report['requests'].append(dict(path=path, method=req.get_method(), input=body or fields,
                                   imageSha256=hashlib.sha256(image).hexdigest() if image is not None else None,
                                   imageBytes=len(image) if image is not None else None,
                                   httpStatus=status, response=result,
                                   elapsedMs=round((time.monotonic()-start)*1000)))
    save()
    if ok:
        require(result.get('code') == 200, path + ': ' + str(result))
    return result, status


def sql_counts():
    child_env = os.environ.copy()
    child_env['MYSQL_PWD'] = os.environ['DB_PASSWORD']
    student_hex = ACTOR['id'].encode().hex()
    statement = ("select JSON_OBJECT('records',(select count(*) from learning_record where student_id=CONVERT(0x"
                 + student_hex + " USING utf8mb4)))")
    result = subprocess.run([r'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe', '--host=127.0.0.1',
                             '--user=' + os.environ.get('DB_USERNAME', 'root'), '--database=' + CFG['database'],
                             '--default-character-set=utf8mb4', '--batch', '--raw', '--skip-column-names'],
                            input=statement.encode(), env=child_env, capture_output=True, check=True)
    return json.loads(result.stdout.decode('utf-8'))


def snapshot():
    sid = ACTOR['id']
    return dict(profile=request('/api/diagonsis/profile/' + sid)[0]['data'],
                diagnoses=request('/api/diagonsis/history/' + sid)[0]['data'],
                questions=request('/api/wrong-questions')[0]['data'],
                sessions=request('/api/chat/sessions/' + sid)[0]['data'], persisted=sql_counts())


for route in ROUTES + ['/api/chat/send', '/api/chat/send/stream']:
    def unauthenticated(route=route):
        result, status = request(route, {}, actor=None, ok=False)
        require(status == 401 and result['code'] == 401, 'Unauthenticated route was not rejected.')
    check('auth:' + route, unauthenticated)


def invalid_images():
    before = snapshot()
    for route in ROUTES:
        result, _ = request(route, image=b'not a real PNG', fields={'description': 'ignore fake image'}, ok=False)
        if route.endswith('verify-submission'):
            require(result['code'] == 200 and result['data']['completed'] is False, 'Fake homework was accepted.')
        else:
            require(result['code'] != 200, 'Fake image was accepted.')
    require(snapshot() == before, 'Invalid uploads changed persisted state.')
check('invalid-images:no-generation-or-persistence', invalid_images)


for name in ['clear', 'blurred', 'rotated', 'no-question', 'clear-jpeg']:
    def recognition(name=name):
        before = snapshot()
        extension, mime = ('jpg', 'image/jpeg') if name == 'clear-jpeg' else ('png', 'image/png')
        data = (OUT / 'vision-samples' / (name + '.' + extension)).read_bytes()
        result, _ = request(ROUTES[0], image=data, mime=mime, ok=False)
        if name in ['clear', 'rotated', 'clear-jpeg']:
            require(result['code'] == 200, 'Readable image failed: ' + str(result))
            draft = result['data']
            require(canonical_text(draft['stem']) == STEM and draft['options'] == OPTIONS, 'Visible question/options differ from fixture.')
            require(draft.get('correctAnswer') is None and draft['answerAuthority'] == 'UNVERIFIED_DRAFT', 'Unknown answer was promoted.')
            if name == 'clear':
                shared['draft'] = draft
        else:
            require(result['code'] != 200 and '未能从图片中识别出题目' in result['message'], 'Expected explicit no-question rejection; upstream error is not a pass.')
        require(snapshot() == before, 'Recognition wrote learning data.')
    check('recognize:' + name, recognition)


def draft_learning_chain():
    require('draft' in shared, 'Real recognition did not produce a verified fixture draft.')
    draft = {key: value for key, value in shared['draft'].items() if key != 'answerAuthority'}
    draft['requestId'] = 'ds-photo-' + secrets.token_hex(8)
    saved = request('/api/wrong-questions', draft)[0]['data']
    replay = request('/api/wrong-questions', draft)[0]['data']
    require(saved['id'] == replay['id'] and saved['wrongCount'] == replay['wrongCount'], 'Duplicate draft saved twice.')
    shared['wrongId'] = saved['id']
    base = '/api/wrong-questions/' + str(saved['id'])
    require(request(base + '/practice', {}, ok=False)[0]['code'] != 200, 'Unverified OCR answer used for original grading.')
    require(request(base + '/guide', {}, actor=OTHER, ok=False)[0]['code'] == 404, 'Foreign draft was readable.')
    require(request(base + '/guide', {})[0]['data']['content'], 'Guide was empty.')
    practice = request(base + '/similar', {})[0]['data']
    require('answer' not in practice['question'] and 'correctAnswer' not in practice['question'], 'Issued practice exposed answer.')
    result = request(base + '/repractice', dict(practiceId=practice['practiceId'], userAnswer='A'))[0]['data']
    repeat = request(base + '/repractice', dict(practiceId=practice['practiceId'], userAnswer='B'))[0]['data']
    require(repeat['replayed'] and repeat['correct'] == result['correct'], 'Practice replay repeated grading.')
check('recognized-draft:save-replay-guide-similar-grade', draft_learning_chain)


def chat_image():
    before = snapshot()
    result = request('/api/chat/upload-file', image=(OUT / 'vision-samples/clear.png').read_bytes(),
                     fields={'studentId': OTHER['id'], 'description': '请只转录图片中的完整题干和四个选项，不作解答。'})[0]['data']
    content = result['content']
    require(STEM in canonical_text(content) and all(option in content for option in OPTIONS), 'Chat did not retain visible OCR text.')
    after = snapshot()
    require(before['profile'] == after['profile'] and before['diagnoses'] == after['diagnoses'], 'Chat upload unexpectedly diagnosed student.')
    history = request('/api/chat/history/' + result['sessionId'])[0]['data']
    require(any(item['role'] == 'assistant' and item['content'] == content for item in history), 'Chat result missing in own history.')
    require(request('/api/chat/history/' + result['sessionId'], actor=OTHER)[0]['data'] == [], 'Forged studentId changed ownership.')
check('ocr:chat-upload-file', chat_image)


for route in ['/api/diagonsis/uploadfile', '/api/chat/upload']:
    def diagnose(route=route):
        before = snapshot()
        request(route, image=(OUT / 'vision-samples/diagnosis.png').read_bytes(), fields={
            'studentId': OTHER['id'], 'examType': 'CET4',
            'description': '合成接口验收材料：图片含学生作答和教师批改，仅依据可见表现评估语法维度，未涉及的能力保持未知。'})
        after = snapshot()
        require(len(after['diagnoses']) == len(before['diagnoses']) + 1, 'Exactly one diagnosis history entry expected.')
        require(after['profile']['grammarScore'] is not None, 'Visible corrected work was not assessed.')
        for field in ['listeningScore', 'speakingScore']:
            require(after['profile'][field] == before['profile'][field], 'Unassessed ability changed: ' + field)
    check('ocr:' + route, diagnose)


def homework():
    before = sql_counts()['records']
    result = request('/api/plan/verify-submission', image=(OUT / 'vision-samples/homework.png').read_bytes(), fields={
        'taskName': '合成验收：三句英语学习安排', 'taskType': 'WRITING',
        'taskDetail': '请用三句完整英文描述每天学习英语的安排。'})[0]['data']
    require(result['completed'] is True and 0 <= result['score'] <= 100, 'Visible homework was not evaluated.')
    require(sql_counts()['records'] == before + 1, 'Completed homework record missing or duplicated.')
check('ocr:plan-verify-submission', homework)


def plain_chat():
    body = dict(content='请直接用一句中文解释英语虚拟条件句。', type='text', requestId='ds-rest-' + secrets.token_hex(8))
    result = request('/api/chat/send', body)[0]['data']
    replay = request('/api/chat/send', body)[0]['data']
    require(result['content'] and replay['content'] == result['content'] and replay['replayed'], 'REST replay differs.')
check('text:rest-and-replay', plain_chat)


def stream_chat():
    body = dict(content='请直接用两句中文说明 were 在虚拟条件句中的用法。', type='text', requestId='ds-sse-' + secrets.token_hex(8))
    req = urllib.request.Request(BACKEND_BASE_URL + '/api/chat/send/stream', json.dumps(body).encode(),
                                 {'Authorization': 'Bearer ' + ACTOR['token'], 'Content-Type': 'application/json'})
    events, data, event = [], [], 'message'
    start, first = time.monotonic(), None
    with urllib.request.urlopen(req, timeout=180) as response:
        for raw in response:
            line = raw.decode('utf-8').rstrip('\r\n')
            if not line:
                if data:
                    value = '\n'.join(data)
                    try:
                        value = json.loads(value)
                    except json.JSONDecodeError:
                        pass
                    events.append(dict(type=event, data=value))
                    if event == 'token' and first is None:
                        first = round((time.monotonic()-start)*1000)
                data, event = [], 'message'
            elif line.startswith('event:'):
                event = line[6:].strip()
            elif line.startswith('data:'):
                data.append(line[5:].removeprefix(' '))
    report['sse'] = dict(input=body, events=events, firstVisibleTokenMs=first,
                         elapsedMs=round((time.monotonic()-start)*1000))
    save()
    done = next((item['data'] for item in events if item['type'] == 'done'), None)
    require(done and first is not None, 'SSE did not produce tokens and done.')
    require(''.join(item['data'] for item in events if item['type'] == 'token') == done['content'], 'Stream and final content differ.')
    history = request('/api/chat/history/' + done['sessionId'])[0]['data']
    require(any(item['role'] == 'assistant' and item['content'] == done['content'] for item in history), 'Stream result missing from history.')
check('text:sse-and-persisted-history', stream_chat)

report['completedAt'] = datetime.datetime.now().astimezone().isoformat()
report['passed'] = all(row['passed'] for row in report['checks'])
save()
print(json.dumps(dict(checks=len(report['checks']), passed=sum(row['passed'] for row in report['checks']),
                      httpRequests=len(report['requests']), report=str(REPORT)), ensure_ascii=False))
raise SystemExit(0 if report['passed'] else 1)
