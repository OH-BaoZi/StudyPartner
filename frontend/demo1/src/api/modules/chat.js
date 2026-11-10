import request from '../request'
import { getToken } from '@/utils/auth'

export const chatAPI = {
  cancel: (requestId) => request.post(`/api/chat/requests/${encodeURIComponent(requestId)}/cancel`, {}, { skipErrorMessage: true, timeout: 5000 }),
  // 发送消息
  sendMessage: (data, config) => request.post('/api/chat/send', data, config),

  // Agent SSE 流式对话：phase 展示 Agent 当前动作，token 增量渲染回答。
  // 失败不再静默降级——抛出带 code 的 StreamError，由 useChatStream 统一编排重试/降级链
  sendStream: async (data, handlers = {}, { signal } = {}) => {
    const fail = (code, message, info) => {
      const err = new Error(message)
      err.code = code
      if (info !== undefined) err.info = info
      return err
    }

    let response
    try {
      response = await fetch(`${import.meta.env.VITE_API_BASE_URL || ''}/api/chat/send/stream`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          ...(getToken() ? { Authorization: `Bearer ${getToken()}` } : {})
        },
        body: JSON.stringify(data),
        signal
      })
    } catch (error) {
      if (signal?.aborted) throw fail('ABORTED', '已停止生成')
      throw fail('NETWORK', error.message || '网络连接失败，请检查网络')
    }

    if (response.status === 401) throw fail('AUTH', '登录已过期，请重新登录')
    if (response.status === 409) throw fail('CONFLICT', '请求仍在处理或写入待核对，请检查已保存结果')
    if (response.status === 403) throw fail('FORBIDDEN', '无权进行此操作')
    if (response.status === 400) throw fail('INVALID', '请求参数无效，请检查后重试')
    if (!response.ok || !response.body) throw fail('HTTP', `服务异常 (HTTP ${response.status})`)
    if (response.headers?.get('content-type')?.includes('application/json')) {
      const result = await response.json()
      const code = result.code === 401 ? 'AUTH' : result.code === 409 ? 'CONFLICT' : result.code === 403 ? 'FORBIDDEN' : 'INVALID'
      throw fail(code, result.message || '请求未能开始', result)
    }

    const reader = response.body.getReader()
    const decoder = new TextDecoder('utf-8')
    let buffer = ''
    let receivedEvent = false
    let receivedToken = false
    let receivedDone = false
    let donePayload = null
    let serverError = null
    const dispatch = (frame) => {
      if (!frame.trim()) return
      const event = (frame.match(/^event:\s*(.+)$/m) || [])[1] || 'message'
      const dataLines = frame
        .split(/\r?\n/)
        .filter((line) => line.startsWith('data:'))
        .map((line) => line.replace(/^data:\s?/, ''))
      if (!dataLines.length) return
      receivedEvent = true
      let payload = dataLines.join('\n')
      try {
        payload = JSON.parse(payload)
      } catch (_) {
        /* plain text */
      }
      if (event === 'token') receivedToken = true
      if (event === 'done') {
        receivedDone = true
        donePayload = payload
      }
      if (event === 'error') serverError = payload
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

    try {
      while (true) {
        const { value, done } = await reader.read()
        if (done) break
        consume(decoder.decode(value, { stream: true }))
      }
      consume(decoder.decode(), true)
    } catch (error) {
      if (signal?.aborted) throw fail('ABORTED', '已停止生成')
      throw fail('NETWORK', error.message || '连接中断')
    } finally {
      // 正常结束是空操作；异常退出时释放连接，避免悬挂的 reader
      reader.cancel().catch(() => {})
    }

    // 收到过 error 事件且没有完整 done 载荷 → 一律按失败走恢复链，
    // 即使之前流出过 token（否则消息会永远卡在 streaming 态）
    if (serverError && !receivedDone) {
      const code = ['CONFLICT', 'INVALID', 'FORBIDDEN', 'AUTH'].includes(serverError?.code) ? serverError.code : 'SERVER'
      throw fail(code, serverError?.message || '服务暂时不可用', serverError)
    }
    if (!receivedDone) throw fail('NETWORK', '连接在确认完成前中断，请恢复同一请求')
    const doneContent =
      donePayload && typeof donePayload === 'object' ? String(donePayload.content || '').trim() : ''
    if ((!receivedDone && !receivedToken) || (receivedDone && !doneContent && !receivedToken)) {
      throw fail('EMPTY', !receivedEvent ? '未收到服务端事件' : '回答内容为空')
    }
    handlers.onComplete?.(donePayload)
    return donePayload
  },

  // 上传文件进行聊天（AI学伴对话使用，不触发学情诊断）
  uploadFile: (formData) =>
    request.post('/api/chat/upload-file', formData, {
      headers: { 'Content-Type': 'multipart/form-data' }
    }),

  // 获取聊天记录
  getHistory: (sessionId) => request.get(`/api/chat/history/${sessionId}`),

  // 获取会话列表
  getSessions: (studentId) => request.get(`/api/chat/sessions/${studentId}`)
}
