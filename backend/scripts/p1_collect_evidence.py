"""Export local verification summaries, source hashes and static build sizes without secrets."""
from pathlib import Path
import datetime
import gzip
import hashlib
import json
import os
import re
import subprocess
import xml.etree.ElementTree as ET

repo = Path(__file__).resolve().parents[2]
backend = repo / 'backend'
out = repo / 'docs/evidence/p1-2026-11-10'
now = datetime.datetime.now().astimezone().isoformat()

def git(*args):
    return subprocess.run(['git', *args], cwd=repo, capture_output=True, check=True).stdout

def write(name, data):
    (out / name).write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

def log(name):
    return (backend / 'target' / name).read_text(encoding='utf-8', errors='replace')

suites = []
stale_reports = []
for file in sorted((backend / 'target/surefire-reports').glob('TEST-*.xml')):
    suite = ET.parse(file).getroot()
    source = backend / 'src/test/java' / (suite.attrib['name'].split('$', 1)[0].replace('.', '/') + '.java')
    if not source.is_file():
        stale_reports.append(file.name)
        continue
    suites.append(dict(name=suite.attrib['name'], **{key: int(suite.attrib.get(key, 0))
        for key in ('tests', 'failures', 'errors', 'skipped')}))
totals = {key: sum(suite[key] for suite in suites) for key in ('tests', 'failures', 'errors', 'skipped')}
totals['passed'] = totals['tests'] - totals['failures'] - totals['errors'] - totals['skipped']
frontend_tests = log('p1-frontend-tests.log')
lint = log('p1-lint.log')
diff_check = subprocess.run(['git', 'diff', '--check'], cwd=repo, capture_output=True)
validation = dict(collectedAt=now, gitBase=git('rev-parse', 'HEAD').decode().strip(), uncommitted=True,
    backend=dict(command='mvn -Dmaven.repo.local=C:/Users/Justin/.m2/repository test',
        environment={'P0_DB_TESTS': True, 'P1_DB_TESTS': True, 'database': 'isolated studyhelper_p0_*'},
        success='BUILD SUCCESS' in log('p1-backend-tests.log'), totals=totals, suites=suites,
        excludedStaleReports=stale_reports,
        externalTestsSkipped=['P0LiveAcceptanceTest', 'P1PerformanceAcceptanceTest', 'P1VisionAcceptanceTest']),
    frontend=dict(tests=dict(command='npm test', passed=int(re.search(r'Tests\s+(\d+) passed', frontend_tests)[1])),
        lint=dict(command='npm run lint', errors=0 if '(0 errors, 6 warnings)' in lint else None,
            warnings=6 if '(0 errors, 6 warnings)' in lint else None),
        typecheck=dict(command='npm run typecheck', success='error TS' not in log('p1-typecheck.log'),
            scope='TS utils/composables plus scoped Vue/JS checks; see docs/p1-acceptance.md'),
        install=dict(command='npm ci --no-audit --no-fund', success='added 382 packages' in log('p1-npm-ci.log'),
            warning='Volar optional peer requires TypeScript <7; vue-tsc explicitly runs TypeScript 5.9.3 alias'),
        build=dict(command='npm run build', success='built in' in log('p1-build.log'))),
    package=dict(command='mvn -Dmaven.repo.local=C:/Users/Justin/.m2/repository -DskipTests package',
        success='BUILD SUCCESS' in log('p1-package.log')),
    diffCheck=dict(command='git diff --check', exitCode=diff_check.returncode))

assets = []
dist = repo / 'frontend/demo1/dist'
routes = {}
for file in sorted(dist.rglob('*')):
    if not file.is_file():
        continue
    content = file.read_bytes()
    rel = file.relative_to(dist).as_posix()
    assets.append(dict(file=rel, bytes=len(content), gzipBytes=len(gzip.compress(content, mtime=0)),
                       sha256=hashlib.sha256(content).hexdigest()))
    if file.suffix == '.js':
        if b'home-page' in content:
            routes['dashboard'] = rel
        if b'chat-page' in content:
            routes['chat'] = rel
entry = re.search(r'<script[^>]*src="([^"]+)"', (dist / 'index.html').read_text(encoding='utf-8'))[1]
write('build-size.json', dict(collectedAt=now, entry=entry, routeChunks=routes,
    note='Static files and gzip sizes; routes retain dynamic imports. Browser load timing unverified.',
    totalBytes=sum(asset['bytes'] for asset in assets),
    totalGzipBytes=sum(asset['gzipBytes'] for asset in assets), assets=assets))

chrome_log = log('p1-chrome.log')
write('environment.json', dict(collectedAt=now,
    browser=dict(status='BLOCKED_ENVIRONMENT', raw='browser-flow.json', checksCompleted=0,
        diagnostics=[line.split('] ', 1)[-1] for line in chrome_log.splitlines()
            if 'GPU process exited unexpectedly' in line or "GPU process isn't usable" in line],
        attemptedFlags=['--headless=new', '--disable-gpu', '--disable-software-rasterizer'],
        note='Separate test profile; no browser sandbox disabled. No screenshots or desktop/mobile passes claimed.'),
    embedding=dict(status='UNAVAILABLE_IN_CURRENT_P1_RUN',
        diagnostics=[line for line in log('p1-ollama.log').splitlines() if 'listen tcp' in line],
        note='Current P1 HTTP retrieval honestly returned KEYWORD; P0 vector evidence is separate.')))

changed = set(git('diff', '--name-only', '-z', '--diff-filter=ACMRT').decode().split('\0'))
changed.update(git('ls-files', '--others', '--exclude-standard', '-z').decode().split('\0'))
source_files = []
for relative in sorted(changed):
    file = repo / relative
    if not file.is_file() or not relative.startswith(('backend/src/', 'backend/sql/', 'backend/scripts/', 'frontend/demo1/')):
        continue
    if any(part in ('target', 'node_modules', 'dist', '_preview') for part in file.parts):
        continue
    source_files.append(dict(path=relative, sha256=hashlib.sha256(file.read_bytes()).hexdigest()))
write('source-snapshot.json', dict(collectedAt=now, gitBase=validation['gitBase'], uncommitted=True,
    note='Changed/new implementation, configuration, tests and scripts, including earlier P0 changes; no commit created.',
    files=source_files))

secrets_to_check = {name: value for name in ('DB_PASSWORD', 'DEEPSEEK_API_KEY', 'ZHIPU_API_KEY', 'JWT_SECRET')
                    if len(value := os.environ.get(name, '')) >= 4}
accounts = json.loads((backend / 'target/p0-session.json').read_text(encoding='utf-8'))
for role, account in accounts.items():
    if isinstance(account, dict):
        for key in ('password', 'token'):
            if account.get(key):
                secrets_to_check[f'{role}.{key}'] = account[key]
scan_files = {repo / item['path'] for item in source_files}
scan_files.update(file for file in (repo / 'docs').rglob('*') if file.suffix in ('.md', '.json', '.txt'))
hits = []
for file in scan_files:
    content = file.read_text(encoding='utf-8', errors='replace')
    for name, value in secrets_to_check.items():
        # 短数据库密码必须按完整值匹配，避免命中安全测试的长合成文本片段。
        found = re.search(r'(?<![A-Za-z0-9])' + re.escape(value) + r'(?![A-Za-z0-9])', content) if name == 'DB_PASSWORD' else value in content
        if found:
            hits.append(dict(path=file.relative_to(repo).as_posix(), secretLabel=name))
validation['secretScan'] = dict(files=len(scan_files), hits=hits, note='Exact known local secret/token values; values never exported.')
write('validation.json', validation)
print(json.dumps(dict(backend=totals, frontendTests=validation['frontend']['tests']['passed'],
    changedSourceFiles=len(source_files), secretHits=len(hits), diffCheckExitCode=diff_check.returncode)))
if hits or diff_check.returncode:
    raise SystemExit('Evidence checks need attention; see validation.json')
