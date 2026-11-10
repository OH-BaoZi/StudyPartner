import fs from 'node:fs/promises'
import path from 'node:path'
import { spawn } from 'node:child_process'
import assert from 'node:assert/strict'

const finalRun = process.argv.includes('--final')
const root = process.cwd()
const accounts = JSON.parse(await fs.readFile(path.join(root, 'target/p0-session.json'), 'utf8'))
const output = path.resolve(root, '../docs/evidence/p0-2026-11-09')
await fs.mkdir(output, { recursive: true })
const chrome = spawn('C:/Program Files/Google/Chrome/Application/chrome.exe', [
  '--headless=new', '--remote-debugging-port=9233', '--no-first-run', '--no-default-browser-check',
  '--user-data-dir=' + path.join(root, 'target/p0-headless-profile'),
  '--window-size=1440,1000', 'about:blank'
], { windowsHide: true, stdio: 'ignore' })
let socket
let send
let evaluate
const report = { finalRun, startedAt: new Date().toISOString(), method: 'headless Chrome CDP, separate test profile', synthetic: true, checks: [], errors: [] }
const pause = ms => new Promise(resolve => setTimeout(resolve, ms))
try {
  let targets
  for (let i = 0; i < 60; i++) {
    try { targets = await (await fetch('http://127.0.0.1:9233/json')).json(); break } catch { await pause(250) }
  }
  if (!targets) throw new Error('Headless Chrome did not start')
  const target = targets.find(item => item.type === 'page')
  socket = new WebSocket(target.webSocketDebuggerUrl)
  await new Promise((resolve, reject) => { socket.addEventListener('open', resolve, { once: true }); socket.addEventListener('error', reject, { once: true }) })
  let sequence = 0
  const pending = new Map()
  socket.addEventListener('message', event => {
    const message = JSON.parse(event.data)
    if (message.id) {
      const call = pending.get(message.id)
      if (call) { pending.delete(message.id); clearTimeout(call.timer); message.error ? call.reject(new Error(JSON.stringify(message.error))) : call.resolve(message.result) }
    }
    if (message.method === 'Runtime.exceptionThrown') report.errors.push(message.params.exceptionDetails.text)
  })
  send = (method, params = {}) => new Promise((resolve, reject) => {
    const id = ++sequence
    const timer = setTimeout(() => { pending.delete(id); reject(new Error('CDP timed out: ' + method)) }, 180000)
    pending.set(id, { resolve, reject, timer })
    socket.send(JSON.stringify({ id, method, params }))
  })
  evaluate = async expression => {
    const value = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })
    if (value.exceptionDetails) throw new Error(value.exceptionDetails.exception?.description || value.exceptionDetails.text)
    return value.result.value
  }
  const waitFor = async (expression, label, ms = 90000) => {
    const start = Date.now()
    while (Date.now() - start < ms) {
      if (await evaluate(expression)) return
      await pause(250)
    }
    throw new Error('Timed out: ' + label)
  }
  await send('Page.enable')
  await send('Runtime.enable')
  await send('Network.enable')
  socket.addEventListener('message', event => {
    const message = JSON.parse(event.data)
    if (message.method === 'Network.responseReceived' && message.params.response.url.includes('/api/wrong-questions')) {
      report.checks.push({ networkUrl: message.params.response.url, httpStatus: message.params.response.status })
    }
  })
  let injection
  const account = async name => {
    if (injection) await send('Page.removeScriptToEvaluateOnNewDocument', { identifier: injection })
    const data = { ...accounts[name] }
    delete data.password
    injection = (await send('Page.addScriptToEvaluateOnNewDocument', { source:
      "localStorage.setItem('study_helper_token'," + JSON.stringify(data.token) + ");localStorage.setItem('study_helper_user'," + JSON.stringify(JSON.stringify(data)) + ");"
    })).identifier
  }
  const go = async url => {
    await send('Page.navigate', { url: 'http://localhost:5173' + url })
    await waitFor("document.readyState==='complete' && document.querySelector('#app')?.children.length>0", 'page mount')
    await evaluate('document.fonts.ready.then(()=>true)')
    await pause(800)
  }
  const capture = async (name, note) => {
    await evaluate("document.querySelector('#p0-proof-label')?.remove();var p0Label=document.createElement('div');p0Label.id='p0-proof-label';p0Label.textContent=" + JSON.stringify('P0合成验收 · ' + note) + ";p0Label.style='position:fixed;bottom:6px;left:6px;z-index:9999;background:#17263b;color:white;font:12px sans-serif;padding:5px 9px;pointer-events:none';document.body.appendChild(p0Label)")
    const screen = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
    await fs.writeFile(path.join(output, name + '.png'), Buffer.from(screen.data, 'base64'))
    report.checks.push({ screenshot: name + '.png', note, url: await evaluate('location.pathname') })
  }
  if (finalRun) {
    const learning = JSON.parse(await fs.readFile(path.join(output, 'learning-flow.json'), 'utf8'))
    await account('blank')
    await go('/')
    await waitFor("document.body.innerText.includes('先完成学情诊断')", 'honest blank guidance')
    await capture('blank-home-final', '空账号：先诊断，无虚构成绩')
    await account('demo')
    await go('/plan/overview')
    await waitFor("document.body.innerText.includes(" + JSON.stringify(String(learning.after.profile.grammarScore)) + ")", 'persisted final grammar profile')
    await capture('final-profile', '三次真实批改后反思：六维画像与知识点分别记录')
    await go('/learning/tasks')
    await waitFor("document.body.innerText.includes('虚拟语气')", 'saved next task')
    await capture('final-plan', '用户显式请求保存的新计划：最新3次练习证据')

    const submitted = learning.requests.filter(item => item.path.endsWith('/repractice') && item.response?.data?.correct === true).at(-1)
    assert(submitted)
    await go('/learning/wrong-questions')
    await evaluate("sessionStorage.setItem(" + JSON.stringify('wrong-practice:' + accounts.demo.id) + "," +
      JSON.stringify(JSON.stringify({ wrongQuestionId: accounts.wrongId, practiceId: submitted.input.practiceId })) + ")")
    await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true })
    await send('Page.reload', { ignoreCache: true })
    await waitFor("!!document.querySelector('.quiz-result')", 'final submitted result from server')
    await evaluate("var p0Modal=document.querySelector('.modal');p0Modal.scrollTop=p0Modal.scrollHeight;[...document.querySelectorAll('.modal-actions button')].find(b=>b.textContent.trim()==='完成').scrollIntoView({block:'center'})")
    const doneRect = await evaluate("({...([...document.querySelectorAll('.modal-actions button')].find(b=>b.textContent.trim()==='完成').getBoundingClientRect().toJSON()),viewport:innerHeight,page:document.documentElement.scrollWidth})")
    assert(doneRect.top >= 0 && doneRect.bottom <= 844)
    assert(doneRect.page <= 390)
    await capture('mobile-practice-final', '390×844：滚动到完成按钮并核对可点击区域')
    await evaluate("[...document.querySelectorAll('.modal-actions button')].find(b=>b.textContent.trim()==='完成').click()")
    await waitFor("!document.querySelector('.modal')", 'mobile done closes modal')
    report.checks.push({ mobileDoneButton: doneRect, clickedAndClosed: true })
    await send('Emulation.clearDeviceMetricsOverride')

    if (!process.argv.includes('--layout-only')) {
    await go('/chat')
    await waitFor("!!document.querySelector('.new-session-btn')", 'chat page')
    await evaluate("document.querySelector('.new-session-btn').click();window.__p0NativeFetch=window.fetch;window.fetch=async (...args)=>{const r=await window.__p0NativeFetch(...args);if(String(args[0]).includes('/api/chat/send/stream'))r.clone().text().then(w=>window.__p0LiveWire=w);return r}")
    const say = async text => {
      await evaluate("var p0Input=document.querySelector('.text-input');p0Input.value=" + JSON.stringify(text) + ";p0Input.dispatchEvent(new Event('input',{bubbles:true}))")
      await pause(100)
      await evaluate("document.querySelector('.send-btn').click()")
    }
    await say('请查学习资料库，比较 If I were you 与 If it rains tomorrow 的条件句，给出资料编号和来源摘录，并用一个问题引导我判断。')
    await waitFor("!document.querySelector('.stop-btn') && document.querySelectorAll('.citation-card').length>0", 'real chat with RAG citations', 180000)
    assert.equal(await evaluate("document.querySelectorAll('.msg-error').length"), 0)
    await evaluate("document.querySelector('.citation-toggle').click()")
    await waitFor("!!document.querySelector('.citation-snippet')", 'citation excerpt expanded')
    await evaluate("document.querySelector('.citation-snippet').scrollIntoView({block:'center'})")
    const citation = await evaluate("({index:document.querySelector('.citation-index').textContent,source:document.querySelector('.citation-source').textContent,snippet:document.querySelector('.citation-snippet').textContent,trace:[...document.querySelectorAll('.step-detail')].map(e=>e.textContent),body:document.querySelector('.message.assistant:last-child .markdown-body')?.innerText,badges:[...document.querySelectorAll('.cite-badge')].map(e=>e.textContent),wire:window.__p0LiveWire})")
    assert(citation.snippet.length > 80)
    assert(citation.source.includes('CC0'))
    assert(citation.trace.some(t => t.includes('混合')))
    assert(citation.badges.length > 0)
    report.checks.push({ realRagCitation: citation })
    await capture('chat-citation', '真实 HYBRID 检索：正文编号、资料来源与展开摘录')

    const safetyWire = await fs.readFile(path.join(root, 'target/p0-safety-wire.txt'), 'utf8')
    await evaluate("window.__p0SafetySnapshots=[];window.__p0SensitiveSeen=false;window.__p0Observer=new MutationObserver(()=>{const t=[...document.querySelectorAll('.message.assistant .markdown-body')].map(e=>e.innerText).join('\\n');if(/SIMULATED_KEY|private draft|NullPointerException/.test(t))window.__p0SensitiveSeen=true;window.__p0SafetySnapshots.push(t)});window.__p0Observer.observe(document.querySelector('.chat-messages'),{subtree:true,childList:true,characterData:true});window.fetch=async (url,options)=>{if(!String(url).includes('/api/chat/send/stream'))return window.__p0NativeFetch(url,options);const p0Bytes=new TextEncoder().encode(" + JSON.stringify(safetyWire) + ");return new Response(new ReadableStream({async start(c){for(let i=0;i<p0Bytes.length;i+=7){c.enqueue(p0Bytes.slice(i,i+7));await new Promise(r=>setTimeout(r,2))}c.close()}}),{headers:{'Content-Type':'text/event-stream'}})}")
    await say('解释虚拟语气（模拟敏感上游安全验收）')
    await waitFor("!document.querySelector('.stop-btn') && document.querySelector('.message.assistant:last-child .markdown-body')?.innerText.includes('回复出现了异常')", 'checked safety fixture rendered')
    const safetyCheck = await evaluate("({sensitiveSeen:window.__p0SensitiveSeen,snapshotCount:window.__p0SafetySnapshots.length,visible:document.querySelector('.message.assistant:last-child .markdown-body').innerText})")
    assert.equal(safetyCheck.sensitiveSeen, false)
    assert(safetyCheck.snapshotCount > 0)
    report.checks.push({ simulatedSensitiveUpstream: true, wireFrom: 'StreamingBrowserFixtureTest: real orchestrator/service/controller, mocked LLM/history', ...safetyCheck })
    await capture('chat-safety-simulated', '模拟上游跨字符敏感文本：页面仅收到检查后的回复')

    await evaluate("window.__p0Observer.disconnect();window.__p0CancelCalls=[];window.fetch=async (url,options)=>{if(String(url).includes('/api/chat/send')){window.__p0CancelCalls.push(String(url));if(!String(url).endsWith('/stream'))throw new Error('Unexpected fallback after cancel');return new Response(new ReadableStream({start(c){options.signal.addEventListener('abort',()=>c.error(new DOMException('Aborted','AbortError')),{once:true})}}),{headers:{'Content-Type':'text/event-stream'}})}return window.__p0NativeFetch(url,options)}")
    await say('取消用例（模拟等待中的上游，不调用真实模型）')
    await waitFor("!!document.querySelector('.stop-btn')", 'cancel button during pending')
    await evaluate("document.querySelector('.stop-btn').click()")
    await waitFor("!!document.querySelector('.msg-stopped') && !document.querySelector('.stop-btn')", 'cancel terminal state')
    await pause(2200)
    const cancelCalls = await evaluate('window.__p0CancelCalls')
    assert.equal(cancelCalls.length, 1)
    report.checks.push({ simulatedPendingUpstream: true, cancelledWithoutRetryOrFallback: true, calls: cancelCalls.length })
    await capture('chat-cancel-simulated', '模拟上游等待：停止后没有重试或降级请求')
    await evaluate('window.fetch=window.__p0NativeFetch')
    }
  } else {
  await account('blank')
  await go('/')
  await waitFor("document.body.innerText.includes('P0空白体验账号')", 'blank account')
  await capture('blank-home', '空账号，无诊断数据')
  await go('/learning/wrong-questions')
  await waitFor("document.body.innerText.includes('还没有错题记录')", 'blank wrong questions')
  await capture('blank-wrong-questions', '空账号，无虚构错题')
  await account('demo')
  await go('/plan/overview')
  await waitFor("document.body.innerText.includes('45')", 'baseline grammar profile')
  await capture('before-plan', '操作前：合成画像与5分钟任务')
  await go('/learning/wrong-questions')
  await waitFor("document.querySelectorAll('.wq-card').length===1", 'baseline wrong question')
  await capture('before-practice', '操作前：原错题未解决')
  await evaluate("document.querySelector('.wq-actions .primary').click()")
  await waitFor("document.querySelectorAll('.quiz-option').length>=2", 'real similar question generation', 20000)
  const stem = await evaluate("document.querySelector('.quiz-stem').textContent")
  await send('Page.reload', { ignoreCache: true })
  await waitFor("document.querySelector('.quiz-stem')?.textContent===" + JSON.stringify(stem), 'pending practice restored from server')
  report.checks.push({ pendingPracticeSurvivesReload: true, stem })
  await evaluate("document.querySelector('.quiz-option').click()")
  await evaluate("[...document.querySelectorAll('.modal-actions button')].find(b=>b.textContent.trim()==='提交答案').click()")
  await waitFor("!!document.querySelector('.quiz-result')", 'server grading')
  const result = await evaluate("document.querySelector('.quiz-result').innerText")
  assert(result.includes('标准答案'))
  assert(result.includes('与六维画像、考试成绩分别记录'))
  await capture('after-practice', '服务端批改与知识点反馈')
  await send('Page.reload', { ignoreCache: true })
  await waitFor("!!document.querySelector('.quiz-result')", 'submitted result restored')
  assert.equal(await evaluate("document.querySelector('.quiz-result').innerText"), result)
  report.checks.push({ submittedResultSurvivesReload: true, text: result })
  await evaluate("[...document.querySelectorAll('.quiz-result button')].find(b=>b.textContent.includes('审核学情')).click()")
  await waitFor("!document.querySelector('.quiz-result button')?.disabled && [...document.querySelectorAll('.quiz-result p')].some(p=>p.textContent.includes('原画像已保留') || p.textContent.includes('画像已更新'))", 'actual reflection result', 180000)
  report.checks.push({ reflectionMessage: await evaluate("document.querySelector('.quiz-result').innerText") })
  await capture('after-reflection', '实际反思审核状态')
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true })
  await send('Page.reload', { ignoreCache: true })
  await waitFor("!!document.querySelector('.quiz-result')", 'mobile result restore')
  const geometry = await evaluate("({viewport:innerWidth,page:document.documentElement.scrollWidth,modal:document.querySelector('.modal').getBoundingClientRect().toJSON()})")
  assert(geometry.modal.left >= 0 && geometry.modal.right <= 391, 'Mobile practice modal overflows')
  report.checks.push({ mobile: geometry })
  await capture('mobile-practice', '390×844 手机尺寸：批改与恢复')
  await send('Emulation.clearDeviceMetricsOverride')
  await evaluate("[...document.querySelectorAll('.modal-actions button')].find(b=>b.textContent.trim()==='完成').click()")
  await go('/plan/overview')
  await capture('after-ui-plan', '页面刷新后的真实画像')
  }
  report.completedAt = new Date().toISOString()
  console.log(finalRun ? 'Final headless checks passed; see recorded checks and scenario labels.' : 'Headless UI checks passed: real generation/submission, pending/result reload, reflection, desktop/mobile screenshots.')
} catch (error) {
  report.failure = error.message
  if (evaluate) report.failurePage = await evaluate('document.body.innerText').catch(() => '')
  if (send) {
    const image = await send('Page.captureScreenshot', { format: 'png' }).catch(() => null)
    if (image) await fs.writeFile(path.join(output, finalRun ? 'browser-final-failure.png' : 'browser-failure.png'), Buffer.from(image.data, 'base64'))
  }
  console.error('Headless UI acceptance failed: ' + error.message)
  process.exitCode = 1
} finally {
  await fs.writeFile(path.join(output, process.argv.includes('--layout-only') ? 'browser-layout-final.json' : finalRun ? 'browser-final.json' : 'browser-raw.json'), JSON.stringify(report, null, 2))
  socket?.close()
  chrome.kill()
}
