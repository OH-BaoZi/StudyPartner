import { afterEach, describe, expect, it, vi } from 'vitest'
import { chatAPI } from '../chat'

vi.mock('../../request', () => ({ default: {} }))
vi.mock('@/utils/auth', () => ({ getToken: () => 'synthetic-test-token' }))

afterEach(() => vi.unstubAllGlobals())

describe('chat SSE wire contract', () => {
  it('preserves input errors from SSE and JSON preflight responses', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(
      'event:error\ndata:{"code":"INVALID","message":"会话标识过长"}\n\n',
      { status: 200, headers: { 'Content-Type': 'text/event-stream' } }
    )))
    await expect(chatAPI.sendStream({ content: 'explain' })).rejects.toMatchObject({ code: 'INVALID', message: '会话标识过长' })
    fetch.mockResolvedValue(new Response('{"code":400,"message":"请求标识无效"}', {
      status: 200, headers: { 'Content-Type': 'application/json' }
    }))
    await expect(chatAPI.sendStream({ content: 'explain' })).rejects.toMatchObject({ code: 'INVALID', message: '请求标识无效' })
  })

  it.each([1, 7, 4096])('preserves text with UTF-8 network chunks of %i bytes', async (size) => {
    const tokens = ['Hello ', ' leading space', '\nnext\n', 'true', '123', '🤖', '\tend']
    const content = tokens.join('')
    const event = (name, data) => 'event:' + name + '\r\ndata:' + JSON.stringify(data) + '\r\n\r\n'
    const wire =
      ':ping\r\n\r\n' +
      event('phase', ' checking\n') +
      tokens.map((value) => event('token', value)).join('') +
      event('done', { content })
    const bytes = new TextEncoder().encode(wire)
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      body: new ReadableStream({
        start(controller) {
          for (let i = 0; i < bytes.length; i += size) controller.enqueue(bytes.slice(i, i + size))
          controller.close()
        }
      })
    }))
    const received = []
    const onPhase = vi.fn()
    const onDone = vi.fn()
    const final = await chatAPI.sendStream({ content: 'explain' }, {
      onToken: (text) => received.push(text),
      onPhase,
      onDone
    })
    expect(received).toEqual(tokens)
    expect(received.join('')).toBe(final.content)
    expect(onPhase).toHaveBeenCalledExactlyOnceWith(' checking\n')
    expect(onDone).toHaveBeenCalledExactlyOnceWith({ content })
  })
})
