/**
 * 聊天流式恢复链决策（纯函数，无 DOM/网络依赖，可单测）。
 * useChatStream 的重试策略唯一来源。
 */

/** 可流式重试的错误类型：网络/HTTP/空响应/服务端/超时 */
const RETRYABLE_CODES = ['NETWORK', 'HTTP', 'EMPTY', 'SERVER', 'TIMEOUT']

/** chat.js 抛出的类型化错误（带 code 标记） */
export interface TypedError {
  code?: string
  message?: string
}

/**
 * 「本次错误 + 已尝试次数 → 是否还值得再流式重试一次」。
 * AUTH（引导登录）与 ABORTED（用户停止）永不重试；未知错误码保守不重试。
 */
export function shouldRetryStream(
  err: TypedError | null | undefined,
  attempt: number,
  maxRetries: number
): boolean {
  const retryable = RETRYABLE_CODES.includes(err?.code ?? '')
  return attempt < maxRetries && retryable
}
