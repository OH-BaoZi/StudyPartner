// @vitest-environment jsdom
import { createApp } from 'vue'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { useStudyTimer } from '../useStudyTimer'

let app, timer
beforeEach(() => {
  vi.useFakeTimers()
  Object.defineProperty(document, 'hidden', { configurable: true, value: false })
  app = createApp({ setup() { timer = useStudyTimer(); return () => null } })
  app.mount(document.createElement('div'))
})
afterEach(() => { app.unmount(); vi.useRealTimers() })
it('does not turn a short visit or hidden/idle time into planned study minutes', () => {
  vi.advanceTimersByTime(300)
  expect(timer.minutes()).toBe(0)
  vi.advanceTimersByTime(60100)
  expect(timer.minutes()).toBe(1)
  Object.defineProperty(document, 'hidden', { configurable: true, value: true })
  vi.advanceTimersByTime(300000)
  expect(timer.minutes()).toBe(1)
  Object.defineProperty(document, 'hidden', { configurable: true, value: false })
  vi.advanceTimersByTime(180000)
  expect(timer.minutes()).toBe(1)
  window.dispatchEvent(new Event('keydown'))
  vi.advanceTimersByTime(60000)
  expect(timer.minutes()).toBe(2)
  app.unmount()
  expect(vi.getTimerCount()).toBe(0)
})
