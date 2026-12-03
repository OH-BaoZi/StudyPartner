"""P1 real HTTP checks; only existing synthetic actors in an isolated database."""
from pathlib import Path
import os, json, secrets, subprocess, urllib.request, urllib.error, time, datetime, re, base64

ROOT = Path(__file__).resolve().parents[1]
BACKEND_BASE_URL = os.environ.get('BACKEND_BASE_URL', 'http://127.0.0.1:8081').rstrip('/')
OUT = Path(os.environ.get('ACCEPTANCE_OUTPUT_DIR', ROOT.parent / 'docs/evidence/p1-2026-11-10')) / 'http-flow.json'
CFG = json.loads((ROOT / 'target/p0-database.json').read_text(encoding='utf-8-sig'))
assert re.fullmatch(r'studyhelper_p0_[a-z0-9_]+', CFG['database'])
accounts = json.loads((ROOT / 'target/p0-session.json').read_text(encoding='utf-8'))
demo, blank = accounts['demo'], accounts['blank']
report = dict(startedAt=datetime.datetime.now().astimezone().isoformat(), synthetic=True,
              database=CFG['database'], initialData='P0明确标记的合成学情；本轮批改、模型和保存均为实际调用', requests=[], streams=[])

def dump():
    OUT.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')

def sql(statement):
    env = os.environ.copy(); env['MYSQL_PWD'] = env['DB_PASSWORD']
    result = subprocess.run([r'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe', '--host=127.0.0.1', '--user=root', '--database='+CFG['database'], '--default-character-set=utf8mb4', '--batch', '--raw', '--skip-column-names'], input=statement.encode('utf-8'), env=env, capture_output=True)
    if result.returncode: raise RuntimeError(result.stderr.decode(errors='replace'))
    return result.stdout.decode('utf-8').strip()

def q(value): return 'CONVERT(0x'+str(value).encode().hex()+' USING utf8mb4)'

def request(path, body=None, actor=demo, allow_error=False, upload=None):
    headers = {'Authorization': 'Bearer '+actor['token'], 'Content-Type': 'application/json'}
    data = None if body is None else json.dumps(body, ensure_ascii=False).encode('utf-8')
    if upload is not None:
        boundary = 'p1'+secrets.token_hex(10)
        headers['Content-Type'] = 'multipart/form-data; boundary='+boundary
        data = ('--'+boundary+'\r\nContent-Disposition: form-data; name="file"; filename="fixture.png"\r\nContent-Type: image/png\r\n\r\n').encode()+upload+('\r\n--'+boundary+'--\r\n').encode()
    start = time.monotonic()
    req = urllib.request.Request(BACKEND_BASE_URL+path, data, headers)
    try:
        with urllib.request.urlopen(req, timeout=180) as response: result=json.load(response); status=response.status
    except urllib.error.HTTPError as e: result=json.loads(e.read()); status=e.code
    report['requests'].append(dict(path=path, input=body, uploadBytes=len(upload) if upload is not None else None,
                                   actor='blank' if actor is blank else 'demo', response=result, httpStatus=status, elapsedMs=round((time.monotonic()-start)*1000)))
    dump()
    if not allow_error: assert result.get('code') == 200, (path, result)
    return result

def stream(content, actor, request_id=None, cancel=False):
    request_id = request_id or 'p1-'+secrets.token_hex(8)
    session = request_id+'-session'
    body=dict(sessionId=session,requestId=request_id,content=content)
    req=urllib.request.Request(BACKEND_BASE_URL+'/api/chat/send/stream', json.dumps(body).encode(),
          {'Authorization':'Bearer '+actor['token'],'Content-Type':'application/json'})
    start=time.monotonic(); events=[]; event='message'; data=[]; first=None; cancel_result=None; cancel_start=None
    with urllib.request.urlopen(req,timeout=180) as response:
        for raw in response:
            line=raw.decode().rstrip('\r\n')
            if not line:
                if data:
                    payload='\n'.join(data)
                    try: payload=json.loads(payload)
                    except json.JSONDecodeError: pass
                    events.append(dict(type=event,data=payload))
                    if event=='token' and first is None: first=round((time.monotonic()-start)*1000)
                    if cancel and event=='phase' and cancel_result is None:
                        time.sleep(.4)
                        cancel_start=time.monotonic()
                        cancel_result=request('/api/chat/requests/'+request_id+'/cancel',{},actor)['data']
                event='message';data=[]
            elif line.startswith('event:'): event=line[6:].strip()
            elif line.startswith('data:'): data.append(line[5:].removeprefix(' '))
    done=next((e['data'] for e in events if e['type']=='done'),None)
    row=dict(actor='blank' if actor is blank else 'demo',input=body,events=events,firstVisibleTokenMs=first,elapsedMs=round((time.monotonic()-start)*1000))
    if cancel:
        row.update(cancelResult=cancel_result,cancelToCloseMs=round((time.monotonic()-cancel_start)*1000))
        row['databaseStatus']=sql('select status from operation_request where student_id='+q(actor['id'])+' and scope=\'CHAT\' and request_id='+q(request_id))
        assert cancel_result['cancelled'] and done is None and row['databaseStatus']=='FAILED'
    else:
        assert done is not None,row
        assert ''.join(e['data'] for e in events if e['type']=='token')==done['content']
    report['streams'].append(row);dump()
    return body,done

before = request('/api/wrong-questions')['data']
invalid = request('/api/wrong-questions/recognize', upload=b'not a real png', allow_error=True)
assert invalid['code'] != 200
image=(OUT.parent/'vision-samples/clear.png').read_bytes()
recognized=request('/api/wrong-questions/recognize',upload=image,allow_error=True)
assert len(request('/api/wrong-questions')['data'])==len(before)
if recognized['code']==200:
    draft=dict(recognized['data']);report['visualSource']='真实GLM识别后核对的草稿'
else:
    draft=dict(stem='If she ___ here, she would help us.',options=['A. is','B. were','C. will be','D. has been'],correctAnswer=None,knowledgePoint='虚拟语气',difficulty=None,analysis=None)
    report['visualSource']='GLM容量不足后人工核对录入合成图片；不计为OCR成功验收'
draft['requestId']='p1-photo-'+secrets.token_hex(6)
saved=request('/api/wrong-questions',draft)['data'];report['savedQuestion']=saved
repeated=request('/api/wrong-questions',draft)['data']
assert saved['id']==repeated['id'] and repeated['wrongCount']==saved['wrongCount']
wrong=saved['id']
assert request(f'/api/wrong-questions/{wrong}/practice',{},allow_error=True)['code']!=200
assert request(f'/api/wrong-questions/{wrong}/guide',{},blank,True)['code']==404
report['guide']=request(f'/api/wrong-questions/{wrong}/guide',{})['data']
practice=request(f'/api/wrong-questions/{wrong}/similar',{})['data']
assert 'answer' not in practice['question'] and 'correctAnswer' not in practice['question']
result=request(f'/api/wrong-questions/{wrong}/repractice',dict(practiceId=practice['practiceId'],userAnswer='A',correctAnswer='A'))['data']
replay=request(f'/api/wrong-questions/{wrong}/repractice',dict(practiceId=practice['practiceId'],userAnswer='B'))['data']
assert replay['replayed'] and replay['correct']==result['correct']
report['practice']=practice;report['result']=result
report['reviewRecord']=next(w for w in request('/api/wrong-questions')['data'] if w['id']==wrong)
assert report['reviewRecord']['dueAt'] is not None
original_plan=request('/api/plan/today/'+demo['id'])['data']
question='请查询我的真实学情和最近练习，给出下一轮5分钟学习建议，说明可核对的依据；没有学情请如实说明并引导补充。只给建议，不生成或保存计划。'
body,response=stream(question,demo)
_,missing=stream(question,blank)
report['personalizedComparison']=dict(demo=response,blank=missing)
recovered=request('/api/chat/send',body)['data'];assert recovered['replayed'] and recovered['content']==response['content']
history=request('/api/chat/history/'+body['sessionId'])['data']
assert len(history)==2
assert [t['tool'] for t in json.loads(history[1]['metadata'])['agentTrace']]==[t['tool'] for t in response['agentTrace']]
assert json.loads(history[1]['metadata'])['citations']==[{k:v for k,v in c.items() if v is not None} for c in response['citations']]
assert request('/api/plan/today/'+demo['id'])['data']['id']==original_plan['id']
plan=request('/api/plan/generate',dict(schedule=[dict(time='19:00',category='grammar',moduleId='p1-grammar',name='P1合成验收：虚拟语气5分钟复习',duration=5)],targetExam='CET4'))['data']
report['planSaveAction']='验收脚本显式确认后保存；两次聊天建议均未保存计划'
report['savedPlan']=plan
assert json.loads(plan['planJson'])['recommendationEvidence']['previousPlanId']==original_plan['id']
assert 'recommendationEvidence' in json.loads(plan['planJson'])['schedule'][0]
stream('请详细讲解英语虚拟语气的三个时间类型，每类写五个例句和引导问题。',demo,cancel=True)
report['completedAt']=datetime.datetime.now().astimezone().isoformat();dump()
print('P1 HTTP learning flow, request replay, recommendation evidence and explicit cancellation checks completed. OCR source is labeled in evidence.')
