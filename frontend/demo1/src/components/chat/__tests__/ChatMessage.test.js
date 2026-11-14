// @vitest-environment jsdom
import { createApp, h, nextTick, ref } from 'vue'
import { describe, it, expect, vi } from 'vitest'
import ChatMessage from '../ChatMessage.vue'

const createMessageApp = (getProps) => createApp({ render: () => h(ChatMessage, getProps()) })

describe('split message component', () => {
  it('sanitizes Markdown, preserves citation indexes, and emits retry without discarding context', async () => {
    const host = document.createElement('div')
    document.body.appendChild(host)
    const retry = vi.fn()
    const message = { id: 5, role: 'assistant', content: '解释[7]<img src=x onerror="alert(1)">', state: 'error', retryContent: '原问题', requestId: 'same-turn', citations: [{ index: 7, title: '真实资料', snippet: '可核对摘录', sourceUrl: 'javascript:alert(1)' }] }
    const app = createMessageApp(() => ({ msg: message, onRetry: retry }))
    app.mount(host)
    try {
      expect(host.querySelector('[onerror]')).toBeNull()
      expect(host.querySelector('.cite-badge').dataset.cite).toBe('7')
      const trigger = host.querySelector('.citations-trigger')
      expect(trigger.textContent).toContain('参考来源')
      expect(trigger.getAttribute('aria-expanded')).toBe('false')
      expect(document.querySelector('.citation-card')).toBeNull()
      trigger.focus()
      trigger.click()
      await nextTick()
      const drawer = document.querySelector('.citations-drawer')
      expect(drawer.closest('[role="dialog"]').textContent).toContain('真实资料')
      expect(drawer.textContent).toContain('[7]')
      expect(drawer.querySelector('a[href]')).toBeNull()
      drawer.querySelector('.citation-toggle').click()
      await nextTick()
      expect(drawer.querySelector('.citation-snippet').textContent).toBe('可核对摘录')
      drawer.querySelector('.el-drawer__close-btn').click()
      await vi.waitFor(() => expect(trigger.getAttribute('aria-expanded')).toBe('false'))
      host.querySelector('.retry-btn').click()
      expect(retry).toHaveBeenCalledWith(expect.objectContaining({ requestId: 'same-turn', retryContent: '原问题' }))
    } finally {
      app.unmount()
      host.remove()
    }
  })

  it('keeps the complete answer expanded before optional learning details as streamed content grows', async () => {
    const host = document.createElement('div')
    document.body.appendChild(host)
    const message = ref({ id: 6, role: 'assistant', content: '', phase: '正在组织回答', state: 'pending' })
    const app = createMessageApp(() => ({ msg: message.value }))
    app.mount(host)
    try {
      expect(host.querySelector('.answer-body')).toBeNull()
      message.value = { ...message.value, content: '## 完整解释\n\n**核心规则**：关注动作与现在的联系。', phase: '', state: 'streaming' }
      await nextTick()
      expect(host.querySelector('.answer-body.streaming h2').textContent).toBe('完整解释')

      const paragraphs = Array.from({ length: 24 }, (_, i) => `第 ${i + 1} 段详细说明，保留每一个例句和完整解释。`)
      message.value = {
        ...message.value, state: 'done',
        content: message.value.content + '\n\n' + paragraphs.join('\n\n') + '\n\n最后一段：完整回答到此结束。',
        memoryInjected: true, contextSummary: '基于本次真实学情',
        agentTrace: [{ tool: 'search_materials', label: '查询学习资料', costMs: 20, success: true }],
        citations: [{ index: 1, title: '本次学习资料', snippet: '原文摘录' }],
        timings: { modelCalls: 1, toolMs: 20, firstVisibleTokenMs: 200, totalMs: 300 }
      }
      await nextTick()
      const body = host.querySelector('.answer-body')
      const details = host.querySelector('.answer-details')
      expect(body.closest('details')).toBeNull()
      expect(body.querySelector('strong').textContent).toBe('核心规则')
      paragraphs.forEach(paragraph => expect(body.textContent).toContain(paragraph))
      expect(body.textContent).toContain('最后一段：完整回答到此结束。')
      expect(body.classList.contains('streaming')).toBe(false)
      expect(details.open).toBe(false)
      expect(body.compareDocumentPosition(details) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
      expect(host.querySelector('.citations')).not.toBeNull()
      details.querySelector('summary').click()
      await nextTick()
      expect(details.open).toBe(true)
      expect(details.textContent).toContain('基于本次真实学情')
      expect(details.textContent).toContain('查询学习资料')
      expect(body.textContent).toContain('最后一段：完整回答到此结束。')
    } finally {
      app.unmount()
      host.remove()
    }
  })
})
