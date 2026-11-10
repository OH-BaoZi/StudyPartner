const { test } = require('node:test')
const assert = require('node:assert/strict')
const core = require('./trial-core.js')
const create = (code = 'T-TEST001', id = 'synthetic-unit-test') => core.createRecord({ participantCode: code, examType: 'CET4', device: 'desktop', browser: 'test', codeVersion: 'unit-test-only', consent: true }, 0, id)
function complete(record) { for (const task of record.tasks) { core.start(record, task.id, 0); core.finish(record, task.id, 'independent', 3000) } record.willingness = 'maybe'; core.finalize(record, 5000); return record }
test('consent is required and only one task can run', () => {
  assert.throws(() => core.createRecord({ consent: false }, 0, 'x'))
  const record = create(); core.start(record, 'diagnosis', 10)
  assert.throws(() => core.start(record, 'citation', 20))
})
test('pause and reload exclude time away; no fabricated success before starting', () => {
  const record = create(); assert.throws(() => core.finish(record, 'diagnosis', 'independent', 10))
  core.start(record, 'diagnosis', 100); core.pause(record, 'diagnosis', 2100); core.start(record, 'diagnosis', 8000)
  const restored = core.validate(core.checkpoint(record, 9000)); assert.equal(restored.tasks[0].elapsedMs, 3000)
  assert.equal(restored.tasks[0].state, 'paused'); assert.equal(core.elapsed(restored.tasks[0], 900000), 3000)
})
test('empty data has missing rates; drafts and duplicate people cannot inflate results', () => {
  assert.equal(core.aggregate([]).tasks[0].completionRate, null)
  assert.equal(core.aggregate([create()]).completedParticipants, 0)
  assert.throws(() => core.aggregate([complete(create()), complete(create('T-TEST001', 'other'))]))
})
test('outcomes use all five tasks and completed time excludes failures', () => {
  const record = create(); core.start(record, 'diagnosis', 0); core.finish(record, 'diagnosis', 'assisted', 1000)
  core.start(record, 'recommendation', 0); core.finish(record, 'recommendation', 'failed', 9000)
  for (const task of record.tasks.slice(2)) core.finish(record, task.id, 'abandoned', 0)
  record.willingness = 'no'; core.finalize(record, 10000)
  const result = core.aggregate([record]); assert.equal(result.tasks[0].completionRate, 1); assert.equal(result.tasks[0].independentRate, 0)
  assert.equal(result.tasks[1].medianCompletedMs, null); assert.equal(result.paymentEvidence, 'none')
})
test('invalid imports and partial complete records are rejected', () => {
  const record = complete(create()); record.tasks[0].elapsedMs = -1; assert.throws(() => core.aggregate([record]))
  const other = complete(create()); other.tasks[0].id = 'citation'; assert.throws(() => core.validate(other))
  const draft = create(); draft.status = 'complete'; assert.throws(() => core.validate(draft))
})
test('CSV escapes quotes, line breaks and spreadsheet formulas', () => {
  const record = complete(create()); record.tasks[0].observation = '=HYPERLINK("x")\nline'
  const csv = core.csv([record]); assert.ok(csv.includes('"\'=HYPERLINK(""x"")\nline"'))
})
