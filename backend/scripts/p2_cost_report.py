"""Compute explicit public-tariff ranges from supplier token counts. Missing is never zero."""
from decimal import Decimal
from pathlib import Path
import datetime
import json
import argparse

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'docs/evidence/p2-2026-11-10'


def price_attempt(attempt, rates):
    result = dict(attempt)
    result.update(costRangeUsd=None, costBasis=None, missingReason=None)
    usage = attempt.get('usage') or {}
    if attempt['status'] != 'HTTP_OK':
        result['missingReason'] = 'failed_cancelled_or_unmetered_attempt_not_assumed_free'
        return result
    if not usage:
        result['missingReason'] = 'supplier_usage_missing'
        return result
    provider = attempt['provider']
    tariff = rates.get(provider)
    if provider == 'embedding':
        result['missingReason'] = 'local_embedding_resource_cost_not_metered'
    elif not tariff or not tariff.get('verified') or attempt.get('requestedModel') not in tariff['requestedModels']:
        result['missingReason'] = 'verified_tariff_for_requested_model_missing'
    elif provider == 'zhipu':
        result.update(costRangeUsd=['0', '0'], costBasis='reported_usage_and_public_free_token_tariff')
    elif provider == 'deepseek':
        prompt, completion = usage.get('prompt_tokens'), usage.get('completion_tokens')
        if prompt is None or completion is None:
            result['missingReason'] = 'required_prompt_or_completion_tokens_missing'
            return result
        if any(not isinstance(value, int) or isinstance(value, bool) or value < 0 for value in usage.values()):
            result['missingReason'] = 'invalid_token_count'
            return result
        hit = usage.get('prompt_cache_hit_tokens', usage.get('cached_tokens'))
        miss = usage.get('prompt_cache_miss_tokens')
        if hit is not None and miss is None:
            miss = prompt - hit
        if miss is not None and hit is None:
            hit = prompt - miss
        if hit is not None and miss is not None and (hit < 0 or miss < 0 or hit + miss != prompt):
            result['missingReason'] = 'inconsistent_cache_token_counts'
            return result
        bounds = []
        for bound in (0, 1):
            h, m = (hit, miss) if hit is not None and miss is not None else ((prompt, 0) if bound == 0 else (0, prompt))
            value = (Decimal(h) * Decimal(tariff['cacheHit'][bound])
                     + Decimal(m) * Decimal(tariff['cacheMiss'][bound])
                     + Decimal(completion) * Decimal(tariff['output'][bound])) / Decimal(rates['unitTokens'])
            bounds.append(format(value, 'f'))
        result.update(costRangeUsd=bounds, costBasis='reported_usage_public_tariff_peak_range' if hit is not None else 'reported_usage_cache_split_missing_and_tariff_range')
    return result


def summarize(raw, rates):
    rows = []
    for sample in raw['samples']:
        attempts = [price_attempt(attempt, rates) for attempt in sample['attempts']]
        priced = [attempt for attempt in attempts if attempt['costRangeUsd'] is not None]
        subtotal = [format(sum((Decimal(attempt['costRangeUsd'][index]) for attempt in priced), Decimal(0)), 'f') for index in (0, 1)] if priced else None
        # Keep token counts grouped by provider/model; an Embedding input count is not chat output.
        groups = {}
        for attempt in attempts:
            key = attempt['provider'] + '/' + attempt['requestedModel']
            group = groups.setdefault(key, dict(attempts=0, usageMissing=0, reportedTokenSubtotal={}))
            group['attempts'] += 1
            group['usageMissing'] += int(not attempt.get('usage'))
            for name, count in (attempt.get('usage') or {}).items():
                group['reportedTokenSubtotal'][name] = group['reportedTokenSubtotal'].get(name, 0) + count
        rows.append(dict(scenario=sample['scenario'], elapsedMs=sample['elapsedMs'], completedWithoutException=sample['completedWithoutException'],
            attemptCount=len(attempts), usageMissingCount=sum(not a.get('usage') for a in attempts), groups=groups,
            pricedAttemptCount=len(priced), pricedSubtotalRangeUsd=subtotal,
            fullTaskCostRangeUsd=subtotal if priced and len(priced) == len(attempts) else None,
            costComplete=bool(priced) and len(priced) == len(attempts), attempts=attempts))
    return dict(collectedAt=datetime.datetime.now().astimezone().isoformat(), gitBase=raw['gitBase'], sourceSnapshot='source-snapshot.json',
        samplesPerScenario=1, synthetic=True, currency='USD', rates='pricing-rates.json', samples=rows,
        interpretation='Measured supplier token usage; costs are computed public-tariff ranges, not actual charges. Missing attempts mean task total is unknown. One sample is not a cost distribution or a service price. Reflection acceptance and retrieval mode must be checked in cost-raw.json.')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--input', type=Path, default=OUT / 'cost-raw.json')
    parser.add_argument('--rates', type=Path, default=OUT / 'pricing-rates.json')
    parser.add_argument('--output', type=Path, default=OUT / 'cost-summary.json')
    args = parser.parse_args()
    raw = json.loads(args.input.read_text(encoding='utf-8'))
    rates = json.loads(args.rates.read_text(encoding='utf-8'))
    report = summarize(raw, rates)
    report.update(rawInput=args.input.name, rates=args.rates.name)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(json.dumps([{k: row[k] for k in ('scenario', 'attemptCount', 'usageMissingCount', 'pricedSubtotalRangeUsd', 'costComplete')}
                      for row in report['samples']], ensure_ascii=False))


if __name__ == '__main__':
    main()
