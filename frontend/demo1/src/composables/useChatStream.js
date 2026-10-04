import { ref } from 'vue'
import { chatAPI } from '@/api/modules/chat'
import { removeToken } from '@/utils/auth'
import router from '@/router'
import { ElMessage } from 'element-plus'

/**
 * 聊天流式编排：把「流式 → 自动重试 → 非流式降级 → 错误」收敛为一条分级恢复链，
 * 并持有 AbortController 支持停止生成与生命周期清理。
 *
 * 恢复链（对流式失败/中断）：
 *   自动重试流式 maxRetries 次（指数退避）
 *   → 仍失败：降级为非流式 /api/chat/send（401 不降级，直接引导登录）
 *   → 降级也失败：抛错给调用方渲染错误气泡
 */
export function useChatStream() {

  /** 是否有流式请求在进行（发送按钮/停止按钮的依据） */
  const streaming = ref(false)
  /** 重试提示文案（phase 区域展示），无重试时为空 */
  const retryNotice = ref('')

  let controller = null

  const sleep = (ms) => new Promise(resolve => setTimeout(resolve, ms))

  const isRetryable = (err) => ['NETWORK', 'HTTP', 'EMPTY', 'SERVER', 'TIMEOUT'].includes(err?.code)

  /** 指数退避：第 1 次等 800ms，第 2 次等 1600ms… */
  const backoff = (attempt) => sleep(800 * Math.pow(2, attempt))

  const handleAuthExpired = () => {
    removeToken()
    ElMessage.error('登录已过期，请重新登录')
    router.push('/auth/login')
  }

  /**
   * 运行一次完整的对话请求（含重试与降级）。
   *
   * @param {Object} options
   * @param {Object} options.payload       发给后端的请求体（studentId/content/sessionId）
   * @param {Object} options.handlers      onPhase/onToken/onDone/onState 回调
   * @param {number} [options.maxRetries]  流式自动重试次数，默认 1
   * @returns {Promise<Object>} 最终回答 payload（流式 done 或非流式响应）
   */
  const run = async ({ payload, handlers = {}, maxRetries = 1 }) => {
    streaming.value = true
    controller = new AbortController()
    try {
      for (let attempt = 0; ; attempt++) {
        let accumulated = ''
        // 首次之后的请求带 retry 标记：后端据此跳过重复落库用户消息
        const requestPayload = attempt === 0 ? payload : { ...payload, retry: true }
        try {
          const result = await chatAPI.sendStream(
            requestPayload,
            {
              onPhase: (phase) => handlers.onPhase?.(phase),
              onToken: (token) => {
                accumulated += token
                handlers.onToken?.(token)
              },
              onDone: (response) => handlers.onDone?.(response)
            },
            { signal: controller.signal }
          )
          const doneContent = result?.content ?? result?.data?.content ?? ''
          if (!accumulated && !String(doneContent).trim()) {
            const err = new Error('回答内容为空')
            err.code = 'EMPTY'
            throw err
          }
          return result
        } catch (err) {
          if (controller.signal.aborted) {
            const abortErr = new Error('已停止生成')
            abortErr.code = 'ABORTED'
            throw abortErr
          }
          if (err.code === 'AUTH') {
            handleAuthExpired()
            throw err
          }
          retryNotice.value = ''
          if (attempt < maxRetries && isRetryable(err)) {
            retryNotice.value = `回答中断，正在自动重连（第 ${attempt + 1} 次）…`
            handlers.onState?.({ type: 'retrying', attempt, error: err })
            await backoff(attempt)
            retryNotice.value = ''
            continue
          }

          // 最终降级：改走非流式接口（同样带 retry 标记防重复落库）；
          // 降级也失败则原样抛给页面渲染错误气泡
          handlers.onState?.({ type: 'fallback', error: err })
          const resp = await chatAPI.sendMessage({
            studentId: payload.studentId,
            sessionId: payload.sessionId,
            content: payload.content,
            retry: true
          })
          handlers.onDone?.(resp)
          return resp
        }
      }
    } finally {
      streaming.value = false
      retryNotice.value = ''
      controller = null
    }
  }

  /** 停止当前生成；页面侧保留已生成内容并标记 stopped */
  const stop = () => {
    controller?.abort()
  }

  return { streaming, retryNotice, run, stop }
}
