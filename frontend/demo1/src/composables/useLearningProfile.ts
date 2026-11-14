import { onMounted, onUnmounted } from 'vue'
import { useLearningProfileStore } from '@/stores/modules/learningProfile'

/** 页面共用最新画像；重新进入、提交成功和返回可见页面时同步。 */
export function useLearningProfile() {
  const store = useLearningProfileStore()
  let release: (() => void) | undefined
  let timer: ReturnType<typeof setInterval> | undefined
  const refreshWhenVisible = () => {
    if (document.visibilityState === 'visible' && Date.now() - store.lastAttemptAt > 15000)
      void store.refresh()
  }
  onMounted(() => {
    release = store.activate()
    window.addEventListener('focus', refreshWhenVisible)
    document.addEventListener('visibilitychange', refreshWhenVisible)
    timer = setInterval(refreshWhenVisible, 60000)
  })
  onUnmounted(() => {
    release?.()
    clearInterval(timer)
    window.removeEventListener('focus', refreshWhenVisible)
    document.removeEventListener('visibilitychange', refreshWhenVisible)
  })
  return store
}
