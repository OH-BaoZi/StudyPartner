import { ref } from 'vue'
import { useStudentStore } from '@/stores/modules/student'

// 全局对话框状态
const isVisible = ref(false)
const mode = ref('login') // 'login' | 'register'
const pendingAction = ref(null) // 登录成功后执行的回调

export function useAuth() {
  const studentStore = useStudentStore()

  // 检查是否已登录，未登录则弹窗
  const requireAuth = (callback = null) => {
    if (studentStore.isLoggedIn) {
      if (callback) callback()
      return true
    }
    // 保存登录后要执行的操作
    pendingAction.value = callback
    mode.value = 'login'
    isVisible.value = true
    return false
  }

  // 打开登录弹窗
  const openLogin = () => {
    mode.value = 'login'
    isVisible.value = true
  }

  // 打开注册弹窗
  const openRegister = () => {
    mode.value = 'register'
    isVisible.value = true
  }

  // 关闭弹窗
  const closeAuth = () => {
    isVisible.value = false
    pendingAction.value = null
  }

  // 登录成功回调
  const onAuthSuccess = () => {
    isVisible.value = false
    if (pendingAction.value) {
      pendingAction.value()
      pendingAction.value = null
    }
  }

  return {
    isVisible,
    mode,
    requireAuth,
    openLogin,
    openRegister,
    closeAuth,
    onAuthSuccess
  }
}
