/* Shared by the offline recorder and node --test. No network or participant identity. */
;(function (root) {
  'use strict'
  const TASKS = [
    { id: 'diagnosis', title: '完成学情诊断', goal: '从首页进入诊断，填写备考目标和当前情况，确认后找到诊断结果。', success: '能找到结果，并说出一项已知或未评估的能力。' },
    { id: 'recommendation', title: '理解推荐依据', goal: '进入学习计划，查看一项任务的推荐依据。需要生成计划时先阅读并确认保存。', success: '用自己的话说明一条实际依据；没有学情时能识别缺失提示。' },
    { id: 'citation', title: '找到资料引用', goal: '在 AI 学伴中询问“请检索资料解释虚拟语气 If I were you，并引用支持解释的原文”，打开引用来源。', success: '找到实际引用、摘录和检索模式；无引用或服务失败如实记失败。' },
    { id: 'exercise', title: '完成一轮练习', goal: '从已有练习或错题同类题进入练习，独立作答并提交一次。', success: '服务端返回批改结果；仅看到出题或点击按钮不算完成。' },
    { id: 'feedback', title: '查看学习反馈', goal: '找到本轮解析、错题或复习入口及可用的推荐依据。', success: '指出错误原因和下一步行动；能区分掌握度、能力画像和考试成绩。' },
  ]
  const OUTCOMES = ['independent', 'assisted', 'failed', 'abandoned']
  const emptyTask = id => ({ id, elapsedMs: 0, state: 'unstarted', outcome: null, observation: '', confusion: '', startedAt: null })
  function createRecord({ participantCode, examType, device, browser, codeVersion, consent }, now, sessionId) {
    if (!consent) throw Error('请先取得用途知情同意')
    if (!/^T-[A-Z0-9]{6,12}$/.test(participantCode)) throw Error('请使用 T- 开头的随机匿名编号')
    if (!['CET4', 'CET6'].includes(examType)) throw Error('请选择备考类型')
    if (!codeVersion.trim()) throw Error('请填写本轮试用的版本标识')
    return { schemaVersion: 1, sessionId, participantCode, examType, device, browser,
      codeVersion: codeVersion.trim(), consent: true, consentVersion: '2026-11-10', startedAt: new Date(now).toISOString(),
      status: 'draft', tasks: TASKS.map(t => emptyTask(t.id)), willingness: null, willingnessReason: '',
      paymentInterview: 'not_asked', paymentEvidence: 'none', facilitatorNotes: '', finishedAt: null }
  }
  function elapsed(task, now) { return task.elapsedMs + (task.state === 'running' ? Math.max(0, now - task.startedAt) : 0) }
  function start(record, id, now) {
    if (record.status !== 'draft' || !record.consent) throw Error('记录已结束或没有同意')
    const task = record.tasks.find(t => t.id === id)
    if (!task || task.state === 'finished') throw Error('任务已结束')
    if (record.tasks.some(t => t.state === 'running')) throw Error('请先暂停当前任务')
    task.state = 'running'; task.startedAt = now
  }
  function pause(record, id, now) {
    const task = record.tasks.find(t => t.id === id)
    if (!task || task.state !== 'running') return
    task.elapsedMs = elapsed(task, now); task.startedAt = null; task.state = 'paused'
  }
  function finish(record, id, outcome, now) {
    if (!OUTCOMES.includes(outcome) || record.status !== 'draft') throw Error('请选择真实任务结果')
    const task = record.tasks.find(t => t.id === id)
    if (!task || task.state === 'finished') throw Error('任务已结束')
    if (task.state === 'unstarted' && outcome !== 'abandoned') throw Error('请先开始计时；未进行请记为未执行')
    pause(record, id, now); task.state = 'finished'; task.outcome = outcome; task.startedAt = null
  }
  function checkpoint(record, now) {
    const copy = JSON.parse(JSON.stringify(record))
    for (const task of copy.tasks) if (task.state === 'running') {
      task.elapsedMs = elapsed(task, now); task.startedAt = null; task.state = 'paused'
    }
    return copy
  }
  function finalize(record, now) {
    if (record.tasks.some(t => t.state !== 'finished')) throw Error('请先记录五项任务的结果（未进行可选未执行）')
    if (!['yes', 'maybe', 'no', 'declined'].includes(record.willingness)) throw Error('请记录继续使用意愿，或选择不回答')
    record.status = 'complete'; record.finishedAt = new Date(now).toISOString()
  }
  function validate(record) {
    if (!record || record.schemaVersion !== 1 || record.consent !== true || !/^T-[A-Z0-9]{6,12}$/.test(record.participantCode || '')
        || typeof record.sessionId !== 'string' || !record.sessionId || !['draft', 'complete'].includes(record.status)
        || !['CET4', 'CET6'].includes(record.examType) || !record.codeVersion || !Number.isFinite(Date.parse(record.startedAt))
        || record.paymentEvidence !== 'none' || record.paymentInterview !== 'not_asked'
        || !Array.isArray(record.tasks) || record.tasks.length !== TASKS.length) throw Error('记录结构或用途同意无效')
    for (const definition of TASKS) {
      const matches = record.tasks.filter(t => t.id === definition.id)
      if (matches.length !== 1) throw Error('任务缺失或重复')
      const task = matches[0]
      if (!Number.isFinite(task.elapsedMs) || task.elapsedMs < 0 || task.elapsedMs > 86400000
          || !['unstarted', 'paused', 'finished'].includes(task.state)
          || (task.state === 'finished' ? !OUTCOMES.includes(task.outcome) : task.outcome !== null)) throw Error('任务结果或计时无效')
      for (const field of ['observation', 'confusion']) if (typeof task[field] !== 'string' || task[field].length > 2000) throw Error('观察记录过长或无效')
    }
    if (record.status === 'complete' && (record.tasks.some(t => t.state !== 'finished')
        || !['yes', 'maybe', 'no', 'declined'].includes(record.willingness) || !Number.isFinite(Date.parse(record.finishedAt)))) throw Error('完整记录缺少结果')
    return record
  }
  function aggregate(records) {
    const people = new Set(), sessions = new Set()
    records.forEach(validate)
    for (const record of records) {
      if (people.has(record.participantCode) || sessions.has(record.sessionId)) throw Error('发现重复参与者或会话，请保留同一人的最终记录后重选')
      people.add(record.participantCode); sessions.add(record.sessionId)
    }
    const complete = records.filter(r => r.status === 'complete')
    const median = values => { const s = [...values].sort((a, b) => a - b); return s.length ? (s[Math.floor((s.length - 1) / 2)] + s[Math.floor(s.length / 2)]) / 2 : null }
    return { schemaVersion: 1, imported: records.length, completedParticipants: complete.length, excludedDrafts: records.length - complete.length,
      versions: [...new Set(complete.map(r => r.codeVersion))],
      tasks: TASKS.map(t => {
        const rows = complete.map(r => r.tasks.find(row => row.id === t.id))
        const count = outcome => rows.filter(row => row.outcome === outcome).length
        return { id: t.id, denominator: rows.length, independent: count('independent'), assisted: count('assisted'), failed: count('failed'), abandoned: count('abandoned'),
          completionRate: rows.length ? (count('independent') + count('assisted')) / rows.length : null,
          independentRate: rows.length ? count('independent') / rows.length : null,
          medianCompletedMs: median(rows.filter(r => ['independent', 'assisted'].includes(r.outcome)).map(r => r.elapsedMs)) }
      }), willingness: Object.fromEntries(['yes', 'maybe', 'no', 'declined'].map(value => [value, complete.filter(r => r.willingness === value).length])),
      willingnessAnswered: complete.filter(r => ['yes', 'maybe', 'no'].includes(r.willingness)).length,
      paymentEvidence: 'none', interpretation: '易用性记录；不能证明成绩提高、付费意愿或实际付费。混合版本应分别汇总。' }
  }
  function csv(records) {
    aggregate(records)
    const cell = value => { let text = value == null ? '' : String(value); if (/^[\s]*[=+\-@]/.test(text)) text = "'" + text; return '"' + text.replaceAll('"', '""') + '"' }
    const header = ['participantCode', 'sessionId', 'codeVersion', 'status', 'examType', 'device', 'task', 'outcome', 'elapsedMs', 'observation', 'confusion', 'willingness', 'willingnessReason']
    return '\uFEFF' + [header, ...records.flatMap(r => r.tasks.map(t => [r.participantCode, r.sessionId, r.codeVersion, r.status, r.examType, r.device, t.id, t.outcome, t.elapsedMs, t.observation, t.confusion, r.willingness, r.willingnessReason]))].map(row => row.map(cell).join(',')).join('\r\n')
  }
  const api = { TASKS, OUTCOMES, createRecord, elapsed, start, pause, finish, checkpoint, finalize, validate, aggregate, csv }
  if (typeof module !== 'undefined' && module.exports) module.exports = api
  else root.TrialCore = api
})(typeof globalThis !== 'undefined' ? globalThis : this)
