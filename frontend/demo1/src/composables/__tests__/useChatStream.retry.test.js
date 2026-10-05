import { describe, it, expect } from 'vitest'
import { shouldRetryStream } from '../../utils/retryPolicy'

/** 恢复链决策纯函数测试：哪些错误值得流式自动重试 */
describe('shouldRetryStream', () => {
  const err = (code) => ({ code })

  it('可重试错误且未达上限 → 重试', () => {
    for (const code of ['NETWORK', 'HTTP', 'EMPTY', 'SERVER', 'TIMEOUT']) {
      expect(shouldRetryStream(err(code), 0, 1)).toBe(true)
    }
  })

  it('达到重试上限 → 不再重试，走降级', () => {
    expect(shouldRetryStream(err('NETWORK'), 1, 1)).toBe(false)
    expect(shouldRetryStream(err('NETWORK'), 2, 1)).toBe(false)
  })

  it('AUTH 永不重试（直接引导登录）', () => {
    expect(shouldRetryStream(err('AUTH'), 0, 3)).toBe(false)
  })

  it('ABORTED 永不重试（用户主动停止）', () => {
    expect(shouldRetryStream(err('ABORTED'), 0, 3)).toBe(false)
  })

  it('未知错误码不重试（保守策略）', () => {
    expect(shouldRetryStream(err('SOMETHING_ELSE'), 0, 3)).toBe(false)
    expect(shouldRetryStream(undefined, 0, 3)).toBe(false)
  })
})
