import request from '../request'
import { getToken } from '@/utils/auth'

export const chatAPI = {
  // 发送消息
  sendMessage: (data) => request.post('/api/chat/send', data),

  // Agent SSE 流式对话：phase 展示 Agent 当前动作，token 增量渲染回答
  sendStream: async (data, handlers = {}) => {
    const fallback = async (reason) => {
      console.warn('[chat] SSE 不可用，回退普通 Agent 接口：', reason)
      const result = await chatAPI.sendMessage(data)
      handlers.onDone?.(result)
      return result
    }

    try {
      const response = await fetch(`${import.meta.env.VITE_API_BASE_URL || ''}/api/chat/send/stream`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          ...(getToken() ? { Authorization: `Bearer ${getToken()}` } : {})
        },
        body: JSON.stringify(data)
      })
      if (!response.ok || !response.body) return fallback(`HTTP ${response.status}`)

      const reader = response.body.getReader()
      const decoder = new TextDecoder('utf-8')
      let buffer = ''
      let receivedEvent = false
      let receivedToken = false
      let receivedDone = false
      let donePayload = null
      const dispatch = (frame) => {
        if (!frame.trim()) return
        const event = (frame.match(/^event:\s*(.+)$/m) || [])[1] || 'message'
        const dataLines = frame.split(/\r?\n/)
          .filter(line => line.startsWith('data:'))
          .map(line => line.replace(/^data:\s?/, ''))
        if (!dataLines.length) return
        receivedEvent = true
        let payload = dataLines.join('\n')
        try { payload = JSON.parse(payload) } catch (_) { /* plain text */ }
        if (event === 'token') receivedToken = true
        if (event === 'done') {
          receivedDone = true
          donePayload = payload
        }
        const callback = handlers[`on${event.charAt(0).toUpperCase()}${event.slice(1)}`]
        if (callback) callback(payload)
      }
      const consume = (chunk, flush = false) => {
        buffer += chunk
        const frames = buffer.split(/\r?\n\r?\n/)
        const remainder = frames.pop() || ''
        frames.forEach(dispatch)
        buffer = flush ? '' : remainder
        if (flush && remainder.trim()) dispatch(remainder)
      }

      while (true) {
        const { value, done } = await reader.read()
        if (done) break
        consume(decoder.decode(value, { stream: true }))
      }
      consume(decoder.decode(), true)
      const doneContent = donePayload && typeof donePayload === 'object' ? String(donePayload.content || '').trim() : ''
      if ((!receivedDone && !receivedToken) || (receivedDone && !doneContent && !receivedToken)) {
        return fallback(!receivedEvent ? '未收到 SSE 事件' : 'SSE 未返回有效内容')
      }
      handlers.onComplete?.(donePayload)
      return donePayload
    } catch (error) {
      return fallback(error.message || 'SSE 请求异常')
    }
  },

  // 上传文件进行聊天（AI学伴对话使用，不触发学情诊断）
  uploadFile: (formData) => request.post('/api/chat/upload-file', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  }),

  // 上传文件并诊断（仅学情诊断页使用）
  uploadAndDiagnose: (formData) => request.post('/api/chat/upload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  }),

  // 提交小测答案
  submitQuiz: (data) => request.post('/api/chat/quiz/submit', data),

  // 获取聊天记录
  getHistory: (sessionId) => request.get(`/api/chat/history/${sessionId}`),

  // 获取会话列表
  getSessions: (studentId) => request.get(`/api/chat/sessions/${studentId}`)

}
