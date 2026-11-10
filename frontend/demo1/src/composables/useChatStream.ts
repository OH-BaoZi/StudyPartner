import type { ChatResponse } from '@/types/learning'
import { ref, type Ref } from 'vue'
import { chatAPI } from '@/api/modules/chat'
import { removeToken } from '@/utils/auth'
import router from '@/router'
import { ElMessage } from 'element-plus'
import { shouldRetryStream } from '@/utils/retryPolicy'

/** 发给后端的对话请求体 */
export interface ChatStreamPayload {
  studentId: string
  requestId?: string
  sessionId?: string
  content: string
  [key: string]: unknown
}

/** 流式过程回调（onPhase 阶段文案 / onToken 增量 / onDone 完成载荷 / onState 恢复链状态） */
export interface ChatStreamHandlers {
  onPhase?: (phase: string) => void
  onToken?: (token: string) => void
  onDone?: (response: ChatResponse) => void
  onState?: (state: { type: string; attempt?: number; error?: unknown }) => void
}

export interface ChatStreamRunOptions {
  payload: ChatStreamPayload
  handlers?: ChatStreamHandlers
  maxRetries?: number
}

/**
 * 恢复链决策已抽到 utils/retryPolicy.ts（shouldRetryStream），此处消费。
 *
 * 聊天流式编排：把「流式 → 自动重试 → 非流式降级 → 错误」收敛为一条分级恢复链，
 * 并持有 AbortController 支持停止生成与生命周期清理。
 *
 * 恢复链（对流式失败/中断）：
 *   自动重试流式 maxRetries 次（指数退避）
 *   → 仍失败：降级为非流式 /api/chat/send（401 不降级，直接引导登录）
 *   → 降级也失败：抛错给调用方渲染错误气泡
 */
export function useChatStream(): {
  streaming: Ref<boolean>
  retryNotice: Ref<string>
  run: (options: ChatStreamRunOptions) => Promise<ChatResponse>
  stop: () => void
} {
  /** 是否有流式请求在进行（发送按钮/停止按钮的依据） */
  const streaming = ref(false)
  /** 重试提示文案（phase 区域展示），无重试时为空 */
  const retryNotice = ref('')

  let controller: AbortController | null = null
  let activeRequestId: string | undefined

  const sleep = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms))

  /** 构造带 code 标记的类型化错误（与 chat.js 的错误约定一致） */
  const typedError = (message: string, code: string): Error & { code: string } => {
    const e = new Error(message) as Error & { code: string }
    e.code = code
    return e
  }

  /** 指数退避：第 1 次等 800ms，第 2 次等 1600ms… */
  const backoff = (attempt: number) => sleep(800 * Math.pow(2, attempt))

  const handleAuthExpired = () => {
    removeToken()
    ElMessage.error('登录已过期，请重新登录')
    router.push('/auth/login')
  }

  /**
   * 运行一次完整的对话请求（含重试与降级）。
   */
  const run = async ({ payload, handlers = {}, maxRetries = 1 }: ChatStreamRunOptions) => {
    payload = { ...payload, requestId: payload.requestId || crypto.randomUUID() }
    activeRequestId = payload.requestId
    streaming.value = true
    controller = new AbortController()
    try {
      for (let attempt = 0; ; attempt++) {
        if (controller.signal.aborted) throw typedError('已停止生成', 'ABORTED')
        let accumulated = ''
        // 重连沿用同一个 requestId，由后端账本保证消息与写工具去重。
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
          const doneContent = result?.content ?? ''
          if (!accumulated && !String(doneContent).trim()) {
            throw typedError('回答内容为空', 'EMPTY')
          }
          return result
        } catch (err) {
          const e = err as Error & { code?: string }
          if (controller.signal.aborted) {
            throw typedError('已停止生成', 'ABORTED')
          }
          if (e.code === 'AUTH') {
            handleAuthExpired()
            throw e
          }
          if (['CONFLICT', 'FORBIDDEN', 'INVALID'].includes(e.code || '')) throw e
          retryNotice.value = ''
          if (shouldRetryStream(e, attempt, maxRetries)) {
            retryNotice.value = `回答中断，正在自动重连（第 ${attempt + 1} 次）…`
            handlers.onState?.({ type: 'retrying', attempt, error: e })
            await backoff(attempt)
            retryNotice.value = ''
            continue
          }

          // 最终降级：改走非流式接口（同样带 retry 标记防重复落库）；
          // 降级也失败则原样抛给页面渲染错误气泡
          handlers.onState?.({ type: 'fallback', error: e })
          const resp = await chatAPI.sendMessage({
            ...payload,
            sessionId: payload.sessionId,
            content: payload.content,
            retry: true
          }, { signal: controller.signal }) as unknown as ChatResponse
          if (controller.signal.aborted) throw typedError('已停止生成', 'ABORTED')
          handlers.onDone?.(resp)
          return resp
        }
      }
    } catch (error) {
      if (controller?.signal.aborted) throw typedError('已停止生成', 'ABORTED')
      throw error
    } finally {
      streaming.value = false
      retryNotice.value = ''
      controller = null
      activeRequestId = undefined
    }
  }

  /** 停止当前生成；页面侧保留已生成内容并标记 stopped */
  const stop = () => {
    controller?.abort()
    if (activeRequestId) chatAPI.cancel(activeRequestId).catch(() => {})
  }

  return { streaming, retryNotice, run, stop }
}
