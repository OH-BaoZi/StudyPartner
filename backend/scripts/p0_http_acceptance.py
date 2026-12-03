"""P0 HTTP acceptance. Only synthetic accounts in studyhelper_p0_*; secrets stay in target/."""
from pathlib import Path
import os,json,secrets,subprocess,urllib.request,urllib.error,sys,time,datetime,re
ROOT=Path(__file__).resolve().parents[1]
BACKEND_BASE_URL=os.environ.get("BACKEND_BASE_URL","http://127.0.0.1:8081").rstrip("/")
LOCAL=ROOT/"target/p0-session.json"
OUT=Path(os.environ.get("ACCEPTANCE_OUTPUT_DIR", ROOT.parent/"docs/evidence/p0-2026-11-09"))/"learning-flow.json"
CFG=json.loads((ROOT/"target/p0-database.json").read_text(encoding="utf-8-sig"))
DB=CFG["database"]
if not re.fullmatch(r"studyhelper_p0_[a-z0-9_]+",DB): raise SystemExit("Isolated database required")
ENV=os.environ.copy()
ENV["MYSQL_PWD"]=ENV.get("DB_PASSWORD","")
if not ENV["MYSQL_PWD"]: raise SystemExit("DB_PASSWORD missing")
MYSQL=r"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
def sql(statement):
    result=subprocess.run([MYSQL,"--host=127.0.0.1","--user="+ENV.get("DB_USERNAME","root"),"--database="+DB,
        "--default-character-set=utf8mb4","--batch","--raw","--skip-column-names"],input=statement.encode("utf-8"),
        env=ENV,capture_output=True)
    if result.returncode: raise RuntimeError(result.stderr.decode("utf-8",errors="replace"))
    return result.stdout.decode("utf-8").strip()
def q(value):
    return "CONVERT(0x"+str(value).encode("utf-8").hex()+" USING utf8mb4)"
def dump():
    OUT.parent.mkdir(parents=True,exist_ok=True)
    OUT.write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
def api(path,body=None,actor=None,method=None,record=True,allow_error=False):
    headers={"Content-Type":"application/json"}
    if actor: headers["Authorization"]="Bearer "+actor["token"]
    request=urllib.request.Request(BACKEND_BASE_URL+path,
        None if body is None else json.dumps(body,ensure_ascii=False).encode("utf-8"),headers,
        method=method or ("POST" if body is not None else "GET"))
    start=time.monotonic()
    try:
        with urllib.request.urlopen(request,timeout=180) as response: result=json.load(response); status=response.status
    except urllib.error.HTTPError as e: result=json.loads(e.read());status=e.code
    if record:
        report["requests"].append(dict(path=path,method=request.method,input=body,response=result,
            httpStatus=status,elapsedMs=round((time.monotonic()-start)*1000)))
        dump()
    if not allow_error and result.get("code")!=200: raise RuntimeError(path+": "+str(result))
    return result
def stream(content,actor,session):
    headers={"Authorization":"Bearer "+actor["token"],"Content-Type":"application/json","Accept":"text/event-stream"}
    request=urllib.request.Request(BACKEND_BASE_URL+"/api/chat/send/stream",
        json.dumps(dict(sessionId=session,content=content,type="text",studentId="FORGED_OTHER_USER")).encode("utf-8"),headers)
    events=[];event="message";data=[];first=None;start=time.monotonic()
    with urllib.request.urlopen(request,timeout=180) as response:
        for raw in response:
            line=raw.decode("utf-8").rstrip("\r\n")
            if not line:
                if data:
                    value="\n".join(data)
                    try: value=json.loads(value)
                    except json.JSONDecodeError: pass
                    events.append(dict(type=event,data=value))
                    if event=="token" and first is None: first=round((time.monotonic()-start)*1000)
                data=[];event="message"
            elif line.startswith("event:"):event=line[6:].strip()
            elif line.startswith("data:"):data.append(line[5:].removeprefix(" "))
    done=next((e["data"] for e in events if e["type"]=="done"),None)
    row=dict(input=content,sessionId=session,events=events,firstVisibleTokenMs=first,
        elapsedMs=round((time.monotonic()-start)*1000),tokenEqualsFinal=done is not None and "".join(e["data"] for e in events if e["type"]=="token")==done.get("content"))
    report["streams"].append(row);dump()
    if done is None: raise RuntimeError("SSE did not complete")
    assert row["tokenEqualsFinal"],"Visible SSE text differs from final response"
    history=api("/api/chat/history/"+session,actor=actor)["data"]
    assert any(h.get("role")=="assistant" and h.get("content")==done["content"] for h in history)
    return done
def snapshot(actor):
    sid=actor["id"]
    return dict(profile=api("/api/diagonsis/profile/"+sid,actor=actor)["data"],
        mastery=api("/api/knowledge-graph/mastery/"+sid,actor=actor)["data"],
        plan=api("/api/plan/today/"+sid,actor=actor)["data"],
        wrongQuestions=api("/api/wrong-questions",actor=actor)["data"],
        persisted=json.loads(sql("select JSON_OBJECT('learningRecords',(select count(*) from learning_record where student_id="+q(sid)+"),'practiceMemories',(select count(*) from learning_memory where student_id="+q(sid)+" and memory_type='PRACTICE_RESULT'),'practiceSubmissions',(select count(*) from wrong_question_practice where student_id="+q(sid)+" and submitted_at is not null))")))
if sys.argv[1:]==["refresh"]:
    accounts=json.loads(LOCAL.read_text(encoding="utf-8"))
    for role in ("blank","demo"):
        actor=accounts[role]
        logged=api("/api/student/login",dict(username=actor["username"],password=actor["password"]),record=False)["data"]
        actor.update(logged)
    LOCAL.write_text(json.dumps(accounts,ensure_ascii=False),encoding="utf-8")
    print("Refreshed synthetic account tokens; credentials remain only in target/.")
elif sys.argv[1:]==["setup"]:
    report=dict(startedAt=datetime.datetime.now().astimezone().isoformat(),database=DB,synthetic=True,
        baselineNote="演示账号初始画像、原错题和5分钟任务为明确标记的合成数据；后续请求及模型输出为本轮实际执行。",
        requests=[],streams=[])
    accounts={}
    suffix=datetime.datetime.now().strftime("%H%M%S")+secrets.token_hex(2)
    for role in ("blank","demo"):
        username="p0_"+role+"_"+suffix
        password=secrets.token_urlsafe(18)
        nick="P0空白体验账号" if role=="blank" else "P0合成演示账号"
        api("/api/student/register",dict(username=username,password=password,nickname=nick),record=False)
        account=api("/api/student/login",dict(username=username,password=password),record=False)["data"]
        account["password"]=password;accounts[role]=account
    blank=accounts["blank"];demo=accounts["demo"];sid=demo["id"]
    assert api("/api/diagonsis/profile/"+blank["id"],actor=blank)["data"] is None
    assert api("/api/wrong-questions",actor=blank)["data"]==[]
    sql("insert ignore into knowledge_graph(knowledge_id,knowledge_name,knowledge_type) values('p0_grammar',"+q("虚拟语气")+",'GRAMMAR')")
    sql("insert into student_profile(student_id,exam_type,target_score,vocabulary_score,grammar_score,reading_score,listening_score,writing_score,speaking_score,weaknesses,strengths,is_active,diagnosed_at) values("
        +q(sid)+",'CET4',425,50,45,50,50,50,50,"+q('["虚拟语气"]')+",'[]',1,NOW())")
    question_id=int(sql("insert into question_bank(stem,options,correct_answer,analysis,knowledge_point,difficulty,is_published,question_type) values("
        +q("If I ___ you, I would review the evidence.")+","+q('["A. am","B. were","C. will be","D. be"]')+",'B',"+q("与现在事实相反的虚拟条件句，be动词用were。")+","+q("虚拟语气")+",3,1,'CHOICE'); select last_insert_id()"))
    sql("insert into wrong_question(student_id,source_type,source_question_id,stem,options,user_answer,correct_answer,analysis,knowledge_id,knowledge_name,difficulty,wrong_count,status,due_at) values("
        +q(sid)+",'TASK_SUBMIT',"+str(question_id)+","+q("If I ___ you, I would review the evidence.")+","+q('["A. am","B. were","C. will be","D. be"]')+",'A','B',"+q("合成初始错题：与现在事实相反，使用were。")+",'p0_grammar',"+q("虚拟语气")+",3,1,'UNRESOLVED',NOW())")
    wrong=int(sql("select max(id) from wrong_question where student_id="+q(sid)))
    plan=api("/api/plan/generate",dict(schedule=[dict(time="19:00",category="grammar",moduleId="p0-subjunctive",name="完成语法训练（虚拟语气，合成演示5分钟）",duration=5)],targetExam="CET4"),actor=demo)["data"]
    accounts["wrongId"]=wrong;accounts["initialPlanId"]=plan["id"]
    LOCAL.write_text(json.dumps(accounts,ensure_ascii=False),encoding="utf-8")
    report["before"]=snapshot(demo)
    report["blank"]=snapshot(blank)
    dump()
    print("Prepared blank and explicitly labeled demo accounts in isolated database; secrets saved only under target/.")
else:
    accounts=json.loads(LOCAL.read_text(encoding="utf-8"));demo=accounts["demo"];blank=accounts["blank"];wrong=accounts["wrongId"]
    report=json.loads(OUT.read_text(encoding="utf-8"))
    if not report.get("previousAttempt"):
        first=OUT.with_name("learning-first-pass.json")
        if not first.exists(): first.write_text(OUT.read_text(encoding="utf-8"),encoding="utf-8")
        report["previousAttempt"]=first.name
        report["streams"]=[]
    report["beforeHttp"]=snapshot(demo)
    stream("请先查询我的真实学情，再查学习资料库，解释 If I were you 的虚拟语气，用一个问题引导我辨别真实条件与非真实假设。",demo,"p0-tutor-"+secrets.token_hex(5))
    practice=api(f"/api/wrong-questions/{wrong}/practice",{},demo)["data"]
    result=api(f"/api/wrong-questions/{wrong}/repractice",dict(practiceId=practice["practiceId"],userAnswer="A",correctAnswer="A",difficulty=1,stem="伪造题干"),demo)["data"]
    assert result["correct"] is False
    first=snapshot(demo)
    repeated=api(f"/api/wrong-questions/{wrong}/repractice",dict(practiceId=practice["practiceId"],userAnswer="B",correctAnswer="B"),demo)["data"]
    assert repeated["correct"] is False and repeated["replayed"] is True
    assert snapshot(demo)["persisted"]==first["persisted"]
    foreign=api(f"/api/wrong-questions/{wrong}/practice/{practice['practiceId']}",actor=blank,allow_error=True)
    assert foreign["code"]==404
    invalid=api(f"/api/wrong-questions/{wrong}/repractice",dict(practiceId="invalid",userAnswer="B"),demo,allow_error=True)
    assert invalid["code"] in (400,404)
    expired=api(f"/api/wrong-questions/{wrong}/practice",{},demo)["data"]
    sql("update wrong_question_practice set expires_at=DATE_SUB(NOW(),INTERVAL 1 DAY) where id="+q(expired["practiceId"])+" and student_id="+q(demo["id"]))
    error=api(f"/api/wrong-questions/{wrong}/repractice",dict(practiceId=expired["practiceId"],userAnswer="B"),demo,allow_error=True)
    assert error["code"]==400
    success=api(f"/api/wrong-questions/{wrong}/practice",{},demo)["data"]
    result=api(f"/api/wrong-questions/{wrong}/repractice",dict(practiceId=success["practiceId"],userAnswer="B",correctAnswer="A"),demo)["data"]
    assert result["correct"] is True and result["originalResolved"] is True
    report["afterPractice"]=snapshot(demo)
    report["reflection"]=api("/api/plan/reflect",{},demo)["data"]
    report["afterReflection"]=snapshot(demo)
    stream("根据我最新一次重练的真实结果，给出下一轮5分钟学习建议：说明最近答对还是答错、仍需验证什么；区分知识点掌握度与六维画像，不要直接声称考试成绩提升。",demo,"p0-followup-"+secrets.token_hex(5))
    before_plan=api("/api/plan/today/"+demo["id"],actor=demo)["data"]
    assert before_plan["id"]==accounts["initialPlanId"],"Advice or reflection silently saved a plan"
    report["planSaveAction"]="验收脚本显式发起保存新计划请求；聊天请求未携带 Agent 写确认头。"
    plan=api("/api/plan/generate",dict(targetExam="CET4",targetScore=425,deadline=(datetime.date.today()+datetime.timedelta(days=7)).isoformat(),
        description="合成验收：按服务端最新画像和最新练习记录，安排1周且只含1个5分钟虚拟语气任务，在detail说明最新练习事实和继续练习依据；不要据一道题声称整体能力提高。"),demo,allow_error=True)
    report["newPlanSaved"]=plan.get("code")==200
    report["after"]=snapshot(demo)
    report["completedAt"]=datetime.datetime.now().astimezone().isoformat()
    dump()
    assert report["newPlanSaved"],"Explicit plan generation failed; previous plan retained, inspect recorded response"
    assert report["after"]["plan"]["id"]!=accounts["initialPlanId"]
    print("Completed real HTTP/SSE flow, grading tamper/ownership/expiry/idempotency checks, reflection and explicit plan save.")
