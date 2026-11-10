/* DOM interaction checks use existing frontend jsdom; no real students or browser claims. */
const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { JSDOM } = require('../../frontend/demo1/node_modules/jsdom')
function page(cached) {
  const dom = new JSDOM(fs.readFileSync(path.join(__dirname, 'index.html'), 'utf8'), { url: 'http://localhost:5180', runScripts: 'outside-only' })
  const { window } = dom
  window.setInterval = () => 0
  window.crypto.randomUUID = () => 'synthetic-dom-test'
  window.confirm = () => true
  window.URL.createObjectURL = () => 'blob:synthetic'
  window.URL.revokeObjectURL = () => {}
  window.HTMLAnchorElement.prototype.click = () => {}
  if (cached) window.localStorage.setItem('studyagent-anonymous-trial-v1', cached)
  for (const file of ['trial-core.js', 'trial-app.js']) window.eval(fs.readFileSync(path.join(__dirname, file), 'utf8'))
  return dom
}
function begin(window) {
  const $ = id => window.document.getElementById(id)
  $('participant').value = 'T-UNIT001'; $('version').value = 'synthetic-dom-test'; $('consent').checked = true; $('begin').click()
}
test('consent gate, five task results, honest finalization and clear', () => {
  const dom = page(), { window } = dom, $ = id => window.document.getElementById(id)
  $('begin').click(); assert.equal($('recorder').hidden, true); assert.match($('notice').textContent, /同意/)
  begin(window); assert.equal(window.document.querySelectorAll('.task').length, 5); assert.equal($('notice').hidden, true)
  $('finalize').click(); assert.match($('notice').textContent, /五项/)
  for (const card of window.document.querySelectorAll('.task')) {
    card.querySelector('button').click(); card.querySelector('select').value = 'independent'; card.querySelector('button.secondary').click()
  }
  $('willingness').value = 'maybe'; $('willingness').dispatchEvent(new window.Event('input')); $('finalize').click()
  const stored = JSON.parse(window.localStorage.getItem('studyagent-anonymous-trial-v1'))
  assert.equal(stored.status, 'complete'); assert.ok(stored.tasks.every(t => t.outcome === 'independent'))
  assert.equal(stored.paymentEvidence, 'none'); assert.equal($('finalize').disabled, true)
  $('reset').click(); assert.equal(window.localStorage.getItem('studyagent-anonymous-trial-v1'), null); assert.equal($('consent').checked, false)
  assert.notEqual($('participant').value, 'T-UNIT001'); dom.window.close()
})
test('refresh restores a paused checkpoint and notes remain inert text', () => {
  const dom = page(), { window } = dom
  begin(window)
  const card = window.document.querySelector('.task'); card.querySelector('button').click()
  const input = card.querySelector('textarea'); input.value = '<img src=x onerror=alert(1)>'; input.dispatchEvent(new window.Event('input'))
  const cached = window.localStorage.getItem('studyagent-anonymous-trial-v1')
  const restored = page(cached), doc = restored.window.document
  assert.equal(JSON.parse(cached).tasks[0].state, 'paused')
  assert.match(doc.getElementById('notice').textContent, /恢复/)
  assert.equal(doc.querySelector('textarea').value, '<img src=x onerror=alert(1)>'); assert.equal(doc.querySelectorAll('img').length, 0)
  restored.window.close(); dom.window.close()
})
