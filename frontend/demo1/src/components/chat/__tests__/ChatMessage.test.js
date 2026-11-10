// @vitest-environment jsdom
import { createApp, h, nextTick } from 'vue'
import { describe, it, expect, vi } from 'vitest'
import ChatMessage from '../ChatMessage.vue'

describe('split message component', () => {
  it('sanitizes Markdown, preserves citation indexes, and emits retry without discarding context', async () => {
    const host = document.createElement('div')
    document.body.appendChild(host)
    const retry = vi.fn()
    const message = { id: 5, role: 'assistant', content: '解释[7]<img src=x onerror="alert(1)">', state: 'error', retryContent: '原问题', requestId: 'same-turn', citations: [{ index: 7, title: '真实资料', snippet: '可核对摘录', sourceUrl: 'javascript:alert(1)' }] }
    const app = createApp({ render: () => h(ChatMessage, { msg: message, onRetry: retry }) })
    app.mount(host)
    expect(host.querySelector('[onerror]')).toBeNull()
    expect(host.textContent).toContain('[7]')
    host.querySelector('.citation-toggle').click()
    await nextTick()
    expect(host.querySelector('.citation-snippet').textContent).toBe('可核对摘录')
    host.querySelector('.retry-btn').click()
    expect(retry).toHaveBeenCalledWith(expect.objectContaining({ requestId: 'same-turn', retryContent: '原问题' }))
    app.unmount(); host.remove()
  })
})
