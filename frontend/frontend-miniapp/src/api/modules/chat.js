/**
 * 对话 / 错题答疑接口
 * 对应 ChatController
 */
import { BASE_URL } from '@/config'
import { get, post } from '../request'
import { getToken } from '@/utils/auth'

export const chatAPI = {
  /** 发送消息（AI 陪练 / 答疑主接口） */
  send: (data) => post('/api/chat/send', data),

  /** SSE 流式发送消息，handlers 接收 phase/token/done/error 事件 */
  sendStream: (data, handlers = {}) => {
    let buffer = ''
    const decode = (chunk) => typeof chunk === 'string' ? chunk : new TextDecoder('utf-8').decode(chunk)
    const dispatch = (frame) => {
      if (!frame.trim()) return
      const event = (frame.match(/^event:\s*(.+)$/m) || [])[1] || 'message'
      const dataLines = frame.split(/\r?\n/)
        .filter(line => line.startsWith('data:'))
        .map(line => line.replace(/^data:\s?/, ''))
      if (!dataLines.length) return
      let payload = dataLines.join('\n')
      try { payload = JSON.parse(payload) } catch (_) { /* plain text */ }
      handlers[`on${event.charAt(0).toUpperCase()}${event.slice(1)}`]?.(payload)
    }
    const consume = (chunk, flush = false) => {
      buffer += decode(chunk)
      const frames = buffer.split(/\r?\n\r?\n/)
      buffer = flush ? '' : (frames.pop() || '')
      frames.forEach(dispatch)
      if (flush) dispatch(buffer)
    }
    const requestTask = uni.request({
      url: BASE_URL + '/api/chat/send/stream',
      method: 'POST',
      data,
      enableChunked: true,
      header: {
        'Content-Type': 'application/json',
        ...(getToken() ? { Authorization: `Bearer ${getToken()}` } : {})
      },
      success: (res) => {
        if (res.statusCode < 200 || res.statusCode >= 300) handlers.onError?.(new Error(`HTTP ${res.statusCode}`))
      },
      fail: (error) => handlers.onError?.(error)
    })
    if (requestTask.onChunkReceived) requestTask.onChunkReceived((event) => consume(event.data))
    return requestTask
  },
  /** 上传文件答疑 */
  upload: (data) => post('/api/chat/upload', data),

  /** 小测提交 */
  submitQuiz: (data) => post('/api/chat/quiz/submit', data),

  /** 会话历史 */
  history: (sessionId) => get(`/api/chat/history/${sessionId}`),

  /** 会话列表 */
  sessions: (studentId) => get(`/api/chat/sessions/${studentId}`)
}

export default chatAPI
