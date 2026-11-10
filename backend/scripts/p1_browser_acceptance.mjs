import fs from 'node:fs/promises'
import path from 'node:path'
import { spawn } from 'node:child_process'
import assert from 'node:assert/strict'

const finalRun = true
const root = process.cwd()
const accounts = JSON.parse(await fs.readFile(path.join(root, 'target/p0-session.json'), 'utf8'))
const output = path.resolve(process.env.ACCEPTANCE_OUTPUT_DIR || path.join(root, '../docs/evidence/p1-2026-11-10'))
await fs.mkdir(output, { recursive: true })
const report = { finalRun, startedAt: new Date().toISOString(), method: 'headless Chrome CDP, separate test profile', synthetic: true, checks: [], errors: [] }
const chromeLog = await fs.open(path.join(root, 'target/full-chrome.log'), 'w')
const chrome = spawn('C:/Program Files/Google/Chrome/Application/chrome.exe', [
  '--headless=new', '--remote-debugging-port=9234', '--no-first-run', '--no-default-browser-check',
  '--disable-gpu', '--disable-software-rasterizer', '--enable-logging=stderr', '--log-level=1',
  '--user-data-dir=' + path.join(root, 'target/full-headless-profile'),
  '--window-size=1440,1000', 'about:blank'
], { windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'] })
chrome.stderr.on('data', chunk => chromeLog.write(chunk).catch(() => {}))
chrome.on('error', error => { report.chromeError = error.message })
let socket
let send
let evaluate
const pause = ms => new Promise(resolve => setTimeout(resolve, ms))
try {
  let targets
  for (let i = 0; i < 20; i++) {
    try { targets = await (await fetch('http://127.0.0.1:9234/json', { signal: AbortSignal.timeout(1000) })).json(); break } catch { await pause(250) }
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
    const timer = setTimeout(() => { pending.delete(id); reject(new Error('CDP timed out: ' + method)) }, method === 'Runtime.evaluate' ? 90000 : 15000)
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
    await evaluate("document.querySelector('#p0-proof-label')?.remove();var p0Label=document.createElement('div');p0Label.id='p0-proof-label';p0Label.textContent=" + JSON.stringify('P1合成验收 · ' + note) + ";p0Label.style='position:fixed;bottom:6px;left:6px;z-index:9999;background:#17263b;color:white;font:12px sans-serif;padding:5px 9px;pointer-events:none';document.body.appendChild(p0Label)")
    const screen = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
    await fs.writeFile(path.join(output, name + '.png'), Buffer.from(screen.data, 'base64'))
    report.checks.push({ screenshot: name + '.png', note, url: await evaluate('location.pathname') })
  }
  const flow = JSON.parse(await fs.readFile(path.join(output, 'http-flow.json'), 'utf8'))
  const api = async (route) => evaluate("fetch(" + JSON.stringify(route) + ",{headers:{Authorization:'Bearer '+localStorage.getItem('study_helper_token')}}).then(r=>r.json())")
  await account('demo')
  await go('/')
  await waitFor("!!document.querySelector('.dashboard-task .recommendation-evidence')", 'home task evidence')
  await evaluate("document.querySelector('.recommendation-evidence summary').click()")
  await capture('dashboard-desktop', '已保存计划与可追溯学情快照')
  assert(await evaluate('document.documentElement.scrollWidth <= innerWidth'), 'desktop horizontal overflow')
  await go('/plan/overview')
  await waitFor("!!document.querySelector('.recommendation-evidence')", 'saved plan evidence')
  await evaluate("document.querySelector('.recommendation-evidence summary').click()")
  await capture('plan-evidence', '已保存的下一轮安排、保留和新增任务')
  await evaluate("Array.from(document.querySelectorAll('a')).find(e=>e.textContent.includes('智能根据学情生成')).click()")
  await waitFor("!!document.querySelector('.el-message-box')", 'explicit plan confirmation')
  await evaluate("Array.from(document.querySelectorAll('.el-message-box button')).find(e=>e.textContent.includes('取消')).click()")
  assert.equal((await api('/api/plan/today/'+accounts.demo.id)).data.id, flow.savedPlan.id)
  report.checks.push({ name: 'plan generation cancellation leaves active plan intact', passed: true })
  await go('/chat')
  await waitFor("!!document.querySelector('.session-item')", 'chat history')
  await evaluate("Array.from(document.querySelectorAll('.session-item')).find(e=>e.textContent.includes('请查询我的真实学情')).click()")
  await waitFor("!!document.querySelector('.citations') && !!document.querySelector('.answer-timings')", 'persisted citations and timing')
  await evaluate("document.querySelector('.citation-toggle')?.click()")
  await capture('chat-citations-desktop', '刷新后工具轨迹、真实引用和耗时仍可核对')
  assert(await evaluate("document.querySelector('.agent-trace-title').textContent.includes('本次学习操作')"))
  // Stop a real request through both browser abort and explicit owned cancellation.
  await evaluate("document.querySelector('.new-session-btn').click();window.__p1Calls=[];window.__p1Fetch=window.fetch;window.fetch=async(...args)=>{if(String(args[0]).includes('/api/chat/'))window.__p1Calls.push({url:String(args[0]),body:args[1]?.body});return window.__p1Fetch(...args)};var box=document.querySelector('.chat-input .text-input');box.value='请详细讲解虚拟语气的三个时间类型，每类给出五个例句并设计引导问题。';box.dispatchEvent(new Event('input',{bubbles:true}));document.querySelector('.send-btn').click()")
  await waitFor("!!document.querySelector('.stop-btn')", 'stop button')
  await pause(650)
  await evaluate("document.querySelector('.stop-btn').click()")
  await waitFor("!!document.querySelector('.msg-stopped')", 'stopped state')
  await pause(1000)
  const calls = await evaluate('window.__p1Calls')
  assert.equal(calls.filter(c=>c.url.endsWith('/api/chat/send/stream')).length, 1)
  assert.equal(calls.filter(c=>c.url.endsWith('/api/chat/send')).length, 0)
  assert(calls.some(c=>c.url.includes('/cancel')))
  report.checks.push({ name: 'stop makes one stream and one explicit cancel with no fallback', calls, passed: true })
  await capture('chat-stopped', '停止后保留上下文，取消上游且不自动降级')
  await go('/learning/wrong-questions')
  await waitFor("!!document.querySelector('.wq-card')", 'wrong questions')
  const wrongId = flow.savedQuestion.id
  await evaluate("Array.from(document.querySelectorAll('.wq-card')).find(e=>e.textContent.includes('#"+wrongId+"')).querySelector('.wq-head').click()")
  await capture('visual-learning-handoff', '真实识别的草稿已确认保存，后续讲解、练习和复习可继续')
  await evaluate("sessionStorage.setItem("+JSON.stringify('wrong-practice:'+accounts.demo.id)+","+JSON.stringify(JSON.stringify({wrongQuestionId:wrongId,practiceId:flow.practice.practiceId}))+ ")")
  await send('Page.reload', { ignoreCache: true })
  await waitFor("!!document.querySelector('.quiz-result .recommendation-evidence')", 'practice feedback evidence')
  await capture('practice-evidence', '服务端批改写入记录，重试恢复同一结果')
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true })
  await capture('practice-mobile', '手机尺寸下查看练习依据')
  assert(await evaluate('document.documentElement.scrollWidth <= innerWidth'), 'mobile practice overflow')
  await evaluate("document.querySelectorAll('.modal-actions button')[0].click()")
  await go('/')
  await waitFor("!!document.querySelector('.dashboard-task')", 'mobile home')
  await capture('dashboard-mobile', '手机尺寸下的学习概览、任务与进度')
  assert(await evaluate('document.documentElement.scrollWidth <= innerWidth'), 'mobile dashboard overflow')
  await send('Page.addScriptToEvaluateOnNewDocument', { source: "Object.defineProperty(window,'SpeechRecognition',{value:undefined,configurable:true});Object.defineProperty(window,'webkitSpeechRecognition',{value:undefined,configurable:true})" })
  await go('/learning/speaking')
  await waitFor("!!document.querySelector('.text-fallback')", 'speech unsupported text fallback')
  await evaluate("var text=document.querySelector('.text-fallback');text.value='I enjoy reading because books help me understand different ideas. For example, I read a short story with my classmates last week and discussed the characters.';text.dispatchEvent(new Event('input',{bubbles:true}));Array.from(document.querySelectorAll('button')).find(e=>e.textContent.includes('使用文字回答评测')).click()")
  await waitFor("!!document.querySelector('.action-section .meeko-btn')", 'text response ready')
  await evaluate("document.querySelector('.action-section .meeko-btn').click()")
  await waitFor("!!document.querySelector('.feedback-section')", 'real transcript assessment')
  assert(await evaluate("document.querySelector('.feedback-section').textContent.includes('不包含发音或声学评测')"))
  assert.equal(await evaluate("Array.from(document.querySelectorAll('.feedback-item .item-label')).some(e=>e.textContent==='发音')"),false)
  await capture('speech-text-fallback', '语音不可用时仍可练习；只评价转写文本')
  await go('/chat')
  await waitFor("!!document.querySelector('.chat-input')", 'chat composer')
  await evaluate("document.querySelector('.new-session-btn').click();window.__p1RealFetch=window.fetch;window.fetch=(url,options)=>String(url).includes('/api/chat/send/stream')?Promise.resolve(new Response('',{status:401})):window.__p1RealFetch(url,options);var box=document.querySelector('.chat-input .text-input');box.value='解释英语条件句';box.dispatchEvent(new Event('input',{bubbles:true}));document.querySelector('.send-btn').click()")
  await waitFor("!localStorage.getItem('study_helper_token')", 'expired login clears token')
  report.checks.push({ name: 'expired login after split clears credentials', passed: true, simulatedHttp401: true })
  report.completedAt = new Date().toISOString()
} catch (error) {
  report.failure = error.message
  process.exitCode = 1
} finally {
  await fs.writeFile(path.join(output, 'browser-flow.json'), JSON.stringify(report, null, 2))
  socket?.close()
  chrome.kill()
  await chromeLog.close()
}
if (report.failure) throw new Error(report.failure)
console.log('P1 desktop/mobile browser flow checks completed')
