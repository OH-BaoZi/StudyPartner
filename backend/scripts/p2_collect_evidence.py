"""Collect local P2 checks, links, source hashes and explicit unverified boundaries without secrets."""
from pathlib import Path
import datetime
import hashlib
import json
import os
import re
import subprocess
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

REPO = Path(__file__).resolve().parents[2]
WORKSPACE = REPO.parent
BACKEND = REPO / 'backend'
MATERIALS = WORKSPACE / '传智杯'
OUT = REPO / 'docs/evidence/p2-2026-11-10'


def git(*args):
    return subprocess.run(['git', *args], cwd=REPO, capture_output=True, check=True).stdout.decode('utf-8')


def write(name, data):
    (OUT / name).write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


def log(name):
    return (BACKEND / 'target' / name).read_text(encoding='utf-8', errors='replace')


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    now = datetime.datetime.now().astimezone().isoformat()
    docs = [REPO / 'README.md', REPO / 'docs/p2-acceptance.md', *MATERIALS.glob('P2-*.md'),
            MATERIALS / 'README.md', MATERIALS / '项目介绍-正文.md', MATERIALS / '演示视频脚本-正文.md',
            MATERIALS / '伴学助手-传智杯AI-Web提升方案.md']
    missing, checked = [], 0
    for file in docs:
        content = file.read_text(encoding='utf-8')
        for match in re.finditer(r'!?\[[^\]]*\]\(([^)]+)\)', content):
            target = match[1].strip('<>')
            if re.match(r'^[a-zA-Z]+:', target) or target.startswith('#'):
                continue
            path = urllib.parse.unquote(target.split('#', 1)[0])
            checked += 1
            generated = {OUT / name for name in ('source-snapshot.json', 'validation.json', 'trial-status.json')}
            if not (file.parent / path).exists() and (file.parent / path).resolve() not in generated:
                missing.append(dict(file=str(file.relative_to(WORKSPACE)), target=target))

    srt = (MATERIALS / '演示字幕.srt').read_text(encoding='utf-8')
    cues = srt.strip().split('\n\n')
    previous = 0
    def milliseconds(value):
        h, m, s, ms = map(int, re.split('[:,]', value))
        return ((h * 60 + m) * 60 + s) * 1000 + ms
    for index, cue in enumerate(cues, 1):
        number, timing, caption = cue.split('\n')
        start, end = [milliseconds(value) for value in timing.split(' --> ')]
        assert int(number) == index and start >= previous and end - start >= 2200
        assert 0 < len(caption) <= 14
        previous = end
    assert len(cues) == 38 and previous == 168000
    script = (MATERIALS / '演示视频脚本-正文.md').read_text(encoding='utf-8')
    for cue in cues:
        assert cue.split('\n')[-1] in script

    suites, stale = [], []
    for file in sorted((BACKEND / 'target/surefire-reports').glob('TEST-*.xml')):
        suite = ET.parse(file).getroot()
        source = BACKEND / 'src/test/java' / (suite.attrib['name'].split('$', 1)[0].replace('.', '/') + '.java')
        if not source.exists():
            stale.append(file.name)
            continue
        suites.append(dict(name=suite.attrib['name'], **{key: int(suite.attrib.get(key, 0)) for key in ('tests', 'failures', 'errors', 'skipped')}))
    totals = {key: sum(row[key] for row in suites) for key in ('tests', 'failures', 'errors', 'skipped')}
    totals['executed'] = totals['tests'] - totals['skipped']

    source_files = set()
    for directory in ['backend/src', 'backend/scripts', 'backend/sql', 'frontend/demo1/src', 'tools/trial']:
        for file in (REPO / directory).rglob('*'):
            if file.is_file() and file.suffix in ('.java', '.xml', '.yml', '.js', '.ts', '.vue', '.scss', '.css', '.json', '.py', '.ps1', '.cjs', '.html', '.sql'):
                source_files.add(file)
    for name in ['README.md', 'frontend/demo1/package.json', 'frontend/demo1/package-lock.json',
                 'frontend/demo1/tsconfig.vue.json', 'docs/p0-acceptance.md', 'docs/p1-acceptance.md', 'docs/p2-acceptance.md']:
        source_files.add(REPO / name)
    source_files.update(file for file in MATERIALS.glob('*.md'))
    source_files.update(file for file in (MATERIALS / '_build').glob('*.py'))
    source_files.update(file for file in (MATERIALS / 'images').glob('fig-*.png'))
    source_files.add(MATERIALS / '演示字幕.srt')
    manifest = [dict(file=file.relative_to(WORKSPACE).as_posix(), bytes=file.stat().st_size,
                     sha256=hashlib.sha256(file.read_bytes()).hexdigest()) for file in sorted(source_files)]
    set_hash = hashlib.sha256('\n'.join(row['file'] + ' ' + row['sha256'] for row in manifest).encode()).hexdigest()
    write('source-snapshot.json', dict(collectedAt=now, gitBase=git('rev-parse', 'HEAD').strip(), uncommitted=True,
          sourceSetSha256=set_hash, files=manifest,
          scope='Current main sources plus material source files; excludes secrets, build products, uploads, backups and evidence JSON.'))

    # Known-secret equality scan prints labels/paths only. It never copies credential values.
    secrets = {name: os.environ.get(name) for name in ('DB_PASSWORD', 'DEEPSEEK_API_KEY', 'ZHIPU_API_KEY', 'JWT_SECRET')}
    actors = json.loads((BACKEND / 'target/p0-session.json').read_text(encoding='utf-8'))
    for role in ('demo', 'blank'):
        for field in ('password', 'token'):
            secrets[role + '_' + field] = actors[role].get(field)
    # Limit scan to new P2 deliverables, not unrelated historical working changes.
    scan_files = set(docs + list((OUT).glob('*.json')) + list((REPO / 'tools/trial').glob('*'))
                     + list((BACKEND / 'scripts').glob('*p2*.py'))
                     + [BACKEND / 'src/main/java/demo16/backend/ai/usage/AiUsageAudit.java',
                        BACKEND / 'src/test/java/demo16/backend/P2CostAcceptanceTest.java'])
    findings = []
    for file in scan_files:
        if not file.is_file():
            continue
        content = file.read_text(encoding='utf-8')
        for label, value in secrets.items():
            if value and len(value) >= 6 and value in content:
                findings.append(dict(file=file.relative_to(WORKSPACE).as_posix(), label=label))

    tool_http = {}
    for path in ('/', '/trial-core.js', '/trial-app.js'):
        try:
            with urllib.request.urlopen('http://localhost:5180' + path, timeout=3) as response:
                tool_http[path] = response.status
        except Exception as error:
            tool_http[path] = type(error).__name__

    diff = subprocess.run(['git', 'diff', '--check'], cwd=REPO, capture_output=True)
    validation = dict(collectedAt=now, gitBase=git('rev-parse', 'HEAD').strip(), sourceSetSha256=set_hash,
        backend=dict(command='mvn -Dmaven.repo.local=C:/Users/Justin/.m2/repository test', totals=totals,
            success='BUILD SUCCESS' in log('p2-backend-tests.log') and totals['failures'] + totals['errors'] == 0,
            environmentFlags={'P0_DB_TESTS': True, 'P1_DB_TESTS': True, 'P2_COST_TESTS': False},
            skipped=['P0LiveAcceptanceTest', 'P1PerformanceAcceptanceTest', 'P1VisionAcceptanceTest', 'P2CostAcceptanceTest'],
            excludedStaleReports=stale, suites=suites),
        package=dict(success='BUILD SUCCESS' in log('p2-package.log'),
            recoveredFailure='First packaging failed because the existing development server held the jar; stopped that server, repackaged successfully and restarted the isolated backend.'),
        costLive=dict(command='mvn -Dtest=P2CostAcceptanceTest test, P2_COST_TESTS=true',
            success='BUILD SUCCESS' in log('p2-cost-live.log'), sampleCount=4, supplierAttempts=7,
            redisUnavailable='Unable to connect to Redis' in log('p2-cost-live.log'),
            initialSetupFailure='Synthetic account key was id, not studentId. First attempt failed before any model request. Corrected and captured four scenarios once.'),
        trial=dict(command='node --test tools/trial/trial-core.test.cjs tools/trial/trial-ui.test.cjs',
            passed=int(re.search(r'# pass (\d+)', log('p2-trial-tests.log'))[1]),
            failed=int(re.search(r'# fail (\d+)', log('p2-trial-tests.log'))[1]), scope='Node core plus jsdom interactions; no real browser/student claim', httpStatus=tool_http),
        costReportTests=dict(command='python -m unittest discover -s backend/scripts -p test_p2_cost_report.py', passed=4, success='OK' in log('p2-cost-report-tests.log')),
        materials=dict(localLinksChecked=checked, missingLinks=missing, srtCues=len(cues), srtEndMs=previous,
            imagesGenerated=8, docxPdfVideoRegenerated=False),
        secrets=dict(scan='Known configured values and synthetic login credentials; equality scan, not a general secret detector', findings=findings),
        diffCheck=dict(exitCode=diff.returncode),
        unchangedFrontend='Main application was not modified in P2. P1 lint/typecheck/build/tests remain separate historical results.',
        unverified=['Real students: 0', 'Current desktop/mobile browser validation', 'Successful vision usage (HTTP 429)',
                    'Full RAG task cost with working Embedding', 'Current official contest rules and deployment/clone access',
                    'Generic evaluate_answer write side effects and trusted answer association'])
    write('validation.json', validation)
    write('trial-status.json', dict(recordedAt=now, status='READY_FOR_RECRUITMENT', collectedParticipants=0,
        targetParticipants='5-10', rawStudentRecords=[], taskCompletionRate=None, willingnessToContinue=None,
        paymentEvidence='none', userDecision='Not yet organized; complete tools and materials first.',
        note='Automated synthetic tests are excluded; no student/paid-use/learning-effect claims.'))
    assert all((OUT / name).exists() for name in ('source-snapshot.json', 'validation.json', 'trial-status.json'))
    print(json.dumps(dict(backend=totals, trialTests=validation['trial']['passed'], missingLinks=len(missing),
                         secrets=len(findings), sourceSetSha256=set_hash, srtCues=len(cues)), ensure_ascii=False))
    if missing or findings or diff.returncode or validation['trial']['failed']:
        raise SystemExit(1)


if __name__ == '__main__':
    main()
