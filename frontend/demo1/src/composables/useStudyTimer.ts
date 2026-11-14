import { onBeforeUnmount } from 'vue'

/** 记录页面可见且近期有操作的学习时间；空闲超过两分钟停止累计。 */
export function useStudyTimer() {
  let seconds = 0
  let lastTick = Date.now()
  let lastActivity = lastTick
  const activity = () => { lastActivity = Date.now() }
  const tick = () => {
    const now = Date.now()
    const delta = Math.min(2, (now - lastTick) / 1000)
    if (!document.hidden && now - lastActivity < 120000) seconds += Math.max(0, delta)
    lastTick = now
  }
  const events = ['pointerdown', 'keydown', 'scroll']
  events.forEach(event => window.addEventListener(event, activity, { passive: true }))
  const interval = setInterval(tick, 1000)
  onBeforeUnmount(() => {
    clearInterval(interval)
    events.forEach(event => window.removeEventListener(event, activity))
  })
  return { minutes: () => { tick(); return Math.floor(seconds / 60) } }
}
