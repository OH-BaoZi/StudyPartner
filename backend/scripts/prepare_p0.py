from pathlib import Path
import os,re,subprocess,json,sys
root=Path(__file__).resolve().parents[1]
db=os.environ.get("P0_DATABASE","studyhelper_p0_20261109")
if not re.fullmatch(r"studyhelper_p0_[a-z0-9_]+",db): raise SystemExit("P0 database name rejected")
exe=Path(r"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe")
env=os.environ.copy()
if not env.get("DB_PASSWORD"): raise SystemExit("DB_PASSWORD missing")
env["MYSQL_PWD"]=env["DB_PASSWORD"]
def sql(query,database=None):
    args=[str(exe),"--host=127.0.0.1","--user="+env.get("DB_USERNAME","root"),"--batch","--skip-column-names","--default-character-set=utf8mb4"]
    if database: args += ["--database="+database]
    proc=subprocess.run(args,input=query.encode("utf-8"),env=env,stdout=subprocess.PIPE,stderr=subprocess.PIPE)
    if proc.returncode: raise SystemExit("MySQL operation failed: "+proc.stderr.decode("utf-8",errors="replace"))
    return proc.stdout.decode("utf-8").strip()
tables=sql("SELECT TABLE_NAME FROM information_schema.TABLES WHERE TABLE_SCHEMA='StudyHelper' AND TABLE_TYPE='BASE TABLE'").splitlines()
sql("CREATE DATABASE IF NOT EXISTS "+db+" CHARACTER SET utf8mb4")
for table in tables:
    if not re.fullmatch(r"[a-z_]+",table): raise SystemExit("Unexpected table name")
    sql("CREATE TABLE IF NOT EXISTS "+db+"."+table+" LIKE StudyHelper."+table)
for database in [db]:
    for migration in ["2026-10-11-learning-memory.sql","2026-11-09-trusted-repractice.sql"]:
        source=(root/"sql"/migration).read_text(encoding="utf-8")
        source=re.sub(r"(?im)^USE StudyHelper;","",source)
        sql(source,database)
(root/"target").mkdir(exist_ok=True)
config={"database":db,"url":"jdbc:mysql://127.0.0.1:3306/"+db+"?useUnicode=true&characterEncoding=utf8&allowPublicKeyRetrieval=true&useSSL=false"}
(root/"target/p0-database.json").write_text(json.dumps(config),encoding="utf-8")
print("Prepared isolated schema "+db+" (structure only); applied migrations only to the isolated database.")
