/* Offline facilitator UI. User supplied text is always rendered as text. */
;(function () {
  'use strict'
  const core = window.TrialCore
  const $ = id => document.getElementById(id)
  const storageKey = 'studyagent-anonymous-trial-v1'
  const labels = { independent: '独立完成', assisted: '协助完成', failed: '失败', abandoned: '未执行 / 主动跳过' }
  let record = null, imported = [], summary = null
  const tell = message => { $('notice').textContent = message; $('notice').hidden = false }
  const run = action => { $('notice').hidden = true; $('notice').textContent = ''; try { action() } catch (error) { tell(error.message) } }
  const text = (tag, value, className) => { const element = document.createElement(tag); element.textContent = value; if (className) element.className = className; return element }
  const browser = /Edg\//.test(navigator.userAgent) ? 'Edge' : /Firefox\//.test(navigator.userAgent) ? 'Firefox' : /Chrome\//.test(navigator.userAgent) ? 'Chrome' : /Safari\//.test(navigator.userAgent) ? 'Safari' : 'Other'
  const newCode = () => 'T-' + crypto.getRandomValues(new Uint32Array(1))[0].toString(36).toUpperCase().padStart(7, '0')
  $('participant').value = newCode()
  function download(name, data, type) {
    const url = URL.createObjectURL(new Blob([data], { type }))
    const a = document.createElement('a'); a.href = url; a.download = name; a.click(); setTimeout(() => URL.revokeObjectURL(url), 1000)
  }
  const current = () => core.checkpoint(record, performance.now())
  const exportRecord = () => download(record.participantCode + '-' + record.sessionId + '.json', JSON.stringify(core.validate(current()), null, 2), 'application/json')
  function save() {
    try { localStorage.setItem(storageKey, JSON.stringify(current())) }
    catch { tell('浏览器无法保存草稿。请及时导出当前 JSON，关闭页面会丢失未导出记录。') }
  }
  function render() {
    $('setup').hidden = !!record; $('recorder').hidden = !record
    if (!record) return
    $('record-title').textContent = record.participantCode + (record.status === 'complete' ? ' · 已结束' : ' · 记录中')
    $('record-meta').textContent = record.examType + ' / ' + record.device + ' / ' + record.browser + ' / ' + record.codeVersion
    $('tasks').replaceChildren()
    for (const [index, definition] of core.TASKS.entries()) {
      const task = record.tasks.find(t => t.id === definition.id)
      const card = text('article', '', 'task')
      card.append(text('h2', (index + 1) + '. ' + definition.title), text('p', definition.goal), text('p', '观察成功标准：' + definition.success, 'muted'))
      const timer = text('span', '', 'timer'); timer.id = 'timer-' + task.id; card.append(timer)
      card.append(text('p', task.outcome ? labels[task.outcome] : ({ unstarted: '尚未开始', running: '计时中', paused: '已暂停' }[task.state]), 'status'))
      const start = text('button', task.state === 'running' ? '暂停' : '开始 / 继续')
      start.disabled = task.state === 'finished' || record.status !== 'draft'
      start.onclick = () => run(() => { task.state === 'running' ? core.pause(record, task.id, performance.now()) : core.start(record, task.id, performance.now()); save(); render() })
      card.append(start)
      const outcomeLabel = text('label', '任务结果')
      const outcomes = document.createElement('select'); outcomes.append(new Option('请选择实际结果', ''))
      core.OUTCOMES.forEach(value => outcomes.append(new Option(labels[value], value)))
      outcomes.value = task.outcome || ''; outcomes.disabled = task.state === 'finished'; outcomeLabel.append(outcomes); card.append(outcomeLabel)
      const finish = text('button', '确认本项结果', 'secondary'); finish.disabled = task.state === 'finished'
      finish.onclick = () => run(() => { core.finish(record, task.id, outcomes.value, performance.now()); save(); render() }); card.append(finish)
      for (const [field, title] of [['observation', '观察证据 / 参与者解释（无需粘贴完整聊天）'], ['confusion', '困惑点 / 提示内容 / 失败原因']]) {
        const label = text('label', title), input = document.createElement('textarea'); input.maxLength = 2000; input.value = task[field]; input.disabled = record.status === 'complete'
        input.oninput = () => { task[field] = input.value; save() }; label.append(input); card.append(label)
      }
      $('tasks').append(card)
    }
    for (const [id, field] of [['willingness', 'willingness'], ['reason', 'willingnessReason'], ['facilitator', 'facilitatorNotes']]) {
      $(id).value = record[field] || ''; $(id).disabled = record.status === 'complete'
      $(id).oninput = () => { record[field] = $(id).value; save() }
    }
    $('finalize').disabled = record.status === 'complete'; tick()
  }
  function tick() {
    if (!record) return
    for (const task of record.tasks) {
      const seconds = Math.floor(core.elapsed(task, performance.now()) / 1000)
      const element = $('timer-' + task.id)
      if (element) element.textContent = Math.floor(seconds / 60) + ':' + String(seconds % 60).padStart(2, '0')
    }
  }
  $('begin').onclick = () => run(() => {
    record = core.createRecord({ participantCode: $('participant').value.trim(), examType: $('exam').value, device: $('device').value,
      browser, codeVersion: $('version').value, consent: $('consent').checked }, Date.now(), crypto.randomUUID())
    save(); render()
  })
  $('reset').onclick = () => run(() => { if (!confirm('清除当前本机记录？已导出的文件需由主持人另行删除。')) return; localStorage.removeItem(storageKey); record = null; $('participant').value = newCode(); $('consent').checked = false; render(); tell('当前本机记录已清除。下一位需重新说明用途并取得同意。') })
  $('export-draft').onclick = () => run(exportRecord)
  $('export-one-csv').onclick = () => run(() => download(record.participantCode + '.csv', core.csv([current()]), 'text/csv;charset=utf-8'))
  $('finalize').onclick = () => run(() => { core.finalize(record, Date.now()); save(); render(); exportRecord(); tell('已生成下载文件。请核对浏览器下载是否完成；需要时可再次导出 JSON。') })
  $('imports').onchange = async () => {
    try {
      summary = null; imported = []; $('summary-json').disabled = true; $('summary-csv').disabled = true; $('summary').replaceChildren()
      const files = [...$('imports').files]
      if (!files.length || files.length > 100 || files.some(f => f.size > 200000)) throw Error('请选择 1–100 个小于 200 KB 的记录文件')
      const records = await Promise.all(files.map(async file => JSON.parse(await file.text())))
      summary = core.aggregate(records); imported = records
      $('notice').hidden = true; $('notice').textContent = ''
      $('summary').append(text('p', '完整参与者 ' + summary.completedParticipants + ' 人；草稿排除 ' + summary.excludedDrafts + ' 份。'))
      if (summary.versions.length > 1) $('summary').append(text('p', '包含多个版本，请按版本重新选择文件。当前仅展示合并数，不适合宣称同版本结果。'))
      const table = document.createElement('table'), head = document.createElement('tr')
      ;['任务', '独立', '协助', '失败', '未执行', '完成率', '完成耗时中位数'].forEach(v => head.append(text('th', v))); table.append(head)
      summary.tasks.forEach((task, i) => { const row = document.createElement('tr'); [core.TASKS[i].title, task.independent, task.assisted, task.failed, task.abandoned, task.completionRate == null ? '无样本' : (task.completionRate * 100).toFixed(1) + '%', task.medianCompletedMs == null ? '无样本' : (task.medianCompletedMs / 1000).toFixed(1) + ' 秒'].forEach(v => row.append(text('td', v))); table.append(row) })
      $('summary').append(table, text('p', summary.interpretation)); $('summary-json').disabled = false; $('summary-csv').disabled = false
    } catch (error) { tell(error.message) }
  }
  $('summary-json').onclick = () => run(() => download('trial-summary.json', JSON.stringify(summary, null, 2), 'application/json'))
  $('summary-csv').onclick = () => run(() => download('trial-records.csv', core.csv(imported), 'text/csv;charset=utf-8'))
  try { const cached = localStorage.getItem(storageKey); if (cached) { record = core.validate(JSON.parse(cached)); tell('已恢复本机记录。上次计时已暂停，请确认后继续。') } }
  catch { tell('本机草稿无法读取。请导入此前导出的 JSON 做汇总，或建立新记录。') }
  render(); setInterval(() => { tick(); if (record && record.status === 'draft') save() }, 1000)
})()
