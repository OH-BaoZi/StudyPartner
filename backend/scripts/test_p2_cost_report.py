"""Synthetic unit fixtures only; these are not student or supplier evaluation records."""
import unittest
from p2_cost_report import price_attempt, summarize

RATES = dict(unitTokens=1000000, deepseek=dict(verified=True, requestedModels=['flash'], cacheHit=['1', '2'], cacheMiss=['3', '4'], output=['5', '6']))


class CostReportTest(unittest.TestCase):
    def attempt(self, usage, status='HTTP_OK'):
        return dict(provider='deepseek', requestedModel='flash', status=status, usage=usage)

    def test_reported_cache_counts_and_missing_fields(self):
        result = price_attempt(self.attempt(dict(prompt_tokens=10, completion_tokens=2, prompt_cache_hit_tokens=4, prompt_cache_miss_tokens=6)), RATES)
        self.assertEqual(['0.000032', '0.000044'], result['costRangeUsd'])
        self.assertIsNone(price_attempt(self.attempt(None), RATES)['costRangeUsd'])
        self.assertIsNone(price_attempt(self.attempt(dict(total_tokens=12)), RATES)['costRangeUsd'])

    def test_missing_cache_counts_use_explicit_range(self):
        result = price_attempt(self.attempt(dict(prompt_tokens=10, completion_tokens=2)), RATES)
        self.assertEqual(['0.00002', '0.000052'], result['costRangeUsd'])
        self.assertIn('cache_split_missing', result['costBasis'])

    def test_failed_attempt_does_not_disappear_from_task_total(self):
        raw = dict(gitBase='test', samples=[dict(scenario='test', elapsedMs=1, completedWithoutException=True,
            attempts=[self.attempt(dict(prompt_tokens=10, completion_tokens=2)), self.attempt(None, 'HTTP_ERROR')])])
        row = summarize(raw, RATES)['samples'][0]
        self.assertEqual(2, row['attemptCount'])
        self.assertFalse(row['costComplete'])
        self.assertIsNone(row['fullTaskCostRangeUsd'])
        self.assertIsNotNone(row['pricedSubtotalRangeUsd'])

    def test_inconsistent_counts_and_unknown_model_are_not_priced(self):
        self.assertIsNone(price_attempt(self.attempt(dict(prompt_tokens=10, completion_tokens=2, prompt_cache_hit_tokens=12)), RATES)['costRangeUsd'])
        attempt = self.attempt(dict(prompt_tokens=10, completion_tokens=2)); attempt['requestedModel'] = 'other'
        self.assertIsNone(price_attempt(attempt, RATES)['costRangeUsd'])


if __name__ == '__main__':
    unittest.main()
