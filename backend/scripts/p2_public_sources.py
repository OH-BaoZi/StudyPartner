"""Snapshot public tariff excerpts and access status; never infer contest rules from old materials."""
from pathlib import Path
from html.parser import HTMLParser
import datetime
import hashlib
import json
import urllib.error
import urllib.request
import argparse

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'docs/evidence/p2-2026-11-10'


class PlainText(HTMLParser):
    def __init__(self):
        super().__init__()
        self.parts, self.skipped = [], 0

    def handle_starttag(self, tag, attrs):
        if tag in ('script', 'style'):
            self.skipped += 1
        if tag in ('tr', 'p', 'h1', 'h2', 'li'):
            self.parts.append('\n')
        if tag in ('td', 'th'):
            self.parts.append(' | ')

    def handle_endtag(self, tag):
        if tag in ('script', 'style'):
            self.skipped = max(0, self.skipped - 1)

    def handle_data(self, data):
        if not self.skipped:
            self.parts.append(data)


def fetch(url):
    row = dict(url=url, retrievedAt=datetime.datetime.now().astimezone().isoformat())
    try:
        with urllib.request.urlopen(url, timeout=20) as response:
            raw = response.read()
            row.update(httpStatus=response.status, finalUrl=response.url, sha256=hashlib.sha256(raw).hexdigest())
        parser = PlainText()
        parser.feed(raw.decode('utf-8'))
        return row, ''.join(parser.parts)
    except urllib.error.HTTPError as error:
        row.update(httpStatus=error.code, errorType=type(error).__name__)
    except Exception as error:
        row.update(httpStatus=None, errorType=type(error).__name__)
    return row, ''


def main():
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument('--output-dir', type=Path, default=OUT)
    directory = args.parse_args().output_dir
    directory.mkdir(parents=True, exist_ok=True)
    if (directory / 'public-sources.json').exists() or (directory / 'pricing-rates.json').exists():
        raise SystemExit('Preserve existing public sources; specify a new --output-dir')
    deepseek, text = fetch('https://api-docs.deepseek.com/quick_start/pricing')
    deepseek['excerpts'] = [line.strip() for line in text.splitlines() if any(
        phrase in line for phrase in ('MODEL VERSION', '1M INPUT', '1M OUTPUT', 'OFF-PEAK', '| PEAK', 'legacy names', 'Peak hours'))]
    expected = ['$0.003', '$0.006', '$0.15', '$0.3', '$0.6', '$1.2']
    deepseek['tariffVerified'] = all(value in text for value in expected) and 'legacy names deepseek-v4-flash' in text
    zhipu, text = fetch('https://docs.bigmodel.cn/cn/guide/models/vlm/glm-4.6v')
    index = text.find('GLM-4.6V-Flash（完全免费）')
    zhipu['excerpts'] = [text[max(0, index - 60):index + 85]] if index >= 0 else []
    zhipu['tariffVerified'] = index >= 0
    repository, _ = fetch('https://gitee.com/iwillfevery1/StudyHelper')
    repository['scope'] = 'Landing-page HTTP access only; does not prove clone permission, branch parity or deployed experience.'
    contest, _ = fetch('https://www.itcast.cn/chuanzhibei/')
    contest['requirementsVerified'] = False
    contest['scope'] = 'Candidate historical organizer URL only. Current official rules, eligibility, originality/re-entry conditions and video limits still require the current rule source.'
    sources = dict(collectedAt=datetime.datetime.now().astimezone().isoformat(), sources={
        'deepseek': deepseek, 'zhipu': zhipu, 'repository': repository, 'contest': contest})
    (directory / 'public-sources.json').write_text(json.dumps(sources, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    rates = dict(schemaVersion=1, currency='USD', unitTokens=1000000, sourceFile='public-sources.json',
        billingEvidence='Public token tariffs only; no invoice, account deduction, exchange rate, tax or discount evidence.',
        deepseek=dict(verified=deepseek['tariffVerified'], requestedModels=['deepseek-v4-flash', 'deepseek-flash'],
            cacheHit=['0.003', '0.006'], cacheMiss=['0.15', '0.3'], output=['0.6', '1.2'],
            interpretation='Range over off-peak and peak rates. Legacy request alias is served and billed as Flash per the captured official page; response model is recorded separately.'),
        zhipu=dict(verified=zhipu['tariffVerified'], requestedModels=['glm-4.6v-flash'], tokenTariff='0',
            interpretation='Publicly free model; missing token usage and failed requests still remain missing in measured cost. Availability and local hosting are not free guarantees.'))
    (directory / 'pricing-rates.json').write_text(json.dumps(rates, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(json.dumps({name: {key: value for key, value in row.items() if key in ('httpStatus', 'tariffVerified', 'requirementsVerified')}
                      for name, row in sources['sources'].items()}, ensure_ascii=False))


if __name__ == '__main__':
    main()
