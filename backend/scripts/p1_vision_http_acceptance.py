"""Four fixed images against the running real vision endpoint. Failures remain evidence."""
from pathlib import Path
import os
import argparse
import json, urllib.request, urllib.error, time, secrets, datetime
root=Path(__file__).resolve().parents[1]
backend_base_url=os.environ.get('BACKEND_BASE_URL','http://127.0.0.1:8081').rstrip('/')
out=Path(os.environ.get('ACCEPTANCE_OUTPUT_DIR', root.parent/'docs/evidence/p1-2026-11-10'))
actor=json.loads((root/'target/p0-session.json').read_text(encoding='utf-8'))['demo']
report=dict(startedAt=datetime.datetime.now().astimezone().isoformat(),synthetic=True,
    model=os.environ.get('VISION_MODEL','deepseek-flash'),provider=os.environ.get('VISION_PROVIDER','deepseek'),samples=[])
parser=argparse.ArgumentParser()
parser.add_argument('--attempts',type=int,choices=[1,2],default=2)
parser.add_argument('--output',default='vision-http.json')
args=parser.parse_args()
if Path(args.output).name != args.output: raise SystemExit('Output must be a filename in the evidence folder')
if (out/args.output).exists(): raise SystemExit('Evidence already exists; use a new output directory or filename')
def save(): (out/args.output).write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
for name in ['clear','blurred','rotated','no-question']:
    row=dict(sample=name,attempts=[]);report['samples'].append(row)
    for attempt in range(args.attempts):
        image=(out/'vision-samples'/f'{name}.png').read_bytes();boundary='p1'+secrets.token_hex(8)
        data=(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{name}.png"\r\nContent-Type: image/png\r\n\r\n').encode()+image+(f'\r\n--{boundary}--\r\n').encode()
        req=urllib.request.Request(backend_base_url+'/api/wrong-questions/recognize',data,{'Authorization':'Bearer '+actor['token'],'Content-Type':'multipart/form-data; boundary='+boundary})
        start=time.monotonic()
        try:
            with urllib.request.urlopen(req,timeout=90) as r: result=json.load(r);status=r.status
        except urllib.error.HTTPError as e: result=json.loads(e.read());status=e.code
        row['attempts'].append(dict(httpStatus=status,response=result,elapsedMs=round((time.monotonic()-start)*1000)));save()
        busy='暂时不可用' in result.get('message','') or '繁忙' in result.get('message','') or result.get('code')==429
        if not busy: break
        if attempt+1<args.attempts: time.sleep(2)
    result=row['attempts'][-1]['response'];readable=name in ['clear','rotated']
    row['expected']='editable question with unknown answer' if readable else 'no question draft'
    row['passed']=(result['code']==200 and result['data']['correctAnswer'] is None) if readable else (result['code']!=200 and '未能从图片中识别出题目' in result['message'])
    save()
report['completedAt']=datetime.datetime.now().astimezone().isoformat();report['passed']=all(x['passed'] for x in report['samples']);save()
print(json.dumps({x['sample']:dict(passed=x['passed'],attempts=len(x['attempts'])) for x in report['samples']}))
if not report['passed']: raise SystemExit('Some real vision checks remain failed or blocked; see evidence.')
