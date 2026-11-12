import { defineStore } from 'pinia'
import { studentAPI } from '@/api/modules/student'
import { setToken, getToken, removeToken } from '@/utils/auth'

export const useStudentStore = defineStore('student', {
  state: () => ({
    token: getToken() || '',
    userInfo: JSON.parse(localStorage.getItem('study_helper_user') || 'null')
  }),

  getters: {
    isLoggedIn: (state) => !!state.token,
    getUserId: (state) => state.userInfo?.id || '',
    getNickname: (state) => state.userInfo?.nickname || '用户'
  },

  actions: {
    async login(loginData) {
      const data = await studentAPI.login(loginData)
      // 后端现在会返回真实 JWT；若缺失则视为登录失败，不再用 mock token 兜底
      if (!data?.token) {
        throw new Error('登录失败：未获取到有效的登录凭证')
      }
      this.token = data.token
      this.userInfo = data
      setToken(this.token)
      localStorage.setItem('study_helper_user', JSON.stringify(data))
      return data
    },

    async register(registerData) {
      return await studentAPI.register(registerData)
    },

    async fetchUserInfo(userId) {
      if (!userId) return null
      const data = await studentAPI.getById(userId)
      this.userInfo = data
      localStorage.setItem('study_helper_user', JSON.stringify(data))
      return data
    },

    async updateAvatar(file) {
      const userId = this.getUserId
      const data = await studentAPI.uploadAvatar(file)
      if (!this.token || this.getUserId !== userId) {
        throw new Error('登录状态已变化，请重新操作')
      }
      if (!data?.avatarUrl) throw new Error('未获取到保存后的头像，请重新操作')
      this.userInfo = { ...this.userInfo, avatarUrl: data.avatarUrl }
      localStorage.setItem('study_helper_user', JSON.stringify(this.userInfo))
      return data
    },

    logout() {
      this.token = ''
      this.userInfo = null
      removeToken()
      localStorage.removeItem('study_helper_user')
    }
  }
})
