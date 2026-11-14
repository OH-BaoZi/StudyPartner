import axios from 'axios'
import { ElMessage } from 'element-plus'
import { getToken, removeToken } from '@/utils/auth'
import router from '@/router'
import { isLearningMutation, notifyLearningUpdated } from '@/utils/learningUpdates'

const request = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '',
  timeout: 120000
})

// 请求拦截器
request.interceptors.request.use(
  (config) => {
    const token = getToken()
    if (token) {
      config.headers['Authorization'] = `Bearer ${token}`
    }
    return config
  },
  (error) => Promise.reject(error)
)

// 响应拦截器
request.interceptors.response.use(
  (response) => {
    const { code, message, data } = response.data
    if (code === 200) {
      if (isLearningMutation(response.config.url, response.config.method)) notifyLearningUpdated()
      return data
    } else if (code === 401) {
      removeToken()
      router.push('/auth/login')
      if (!response.config.skipErrorMessage) ElMessage.error('登录已过期，请重新登录')
      return Promise.reject(new Error(message))
    } else {
      const error = new Error(message || '请求失败')
      error.code = code === 409 ? 'CONFLICT' : 'INVALID'
      error.status = code
      if (!response.config.skipErrorMessage) ElMessage.error(message || '请求失败')
      return Promise.reject(error)
    }
  },
  (error) => {
    error.status = error.response?.status
    if (error.status === 409) { error.code = 'CONFLICT'; error.message = error.response?.data?.message || '请求处理中，请检查已保存结果' }
    // 后端以 HTTP 401 拒绝（token 缺失/过期/伪造），axios 会走 error 分支而非上面的 code===401 分支
    if (error.response?.status === 401) {
      removeToken()
      router.push('/auth/login')
      if (!error.config?.skipErrorMessage) ElMessage.error('登录已过期，请重新登录')
    } else {
      if (!error.config?.skipErrorMessage) ElMessage.error(error.message || '网络错误')
    }
    return Promise.reject(error)
  }
)

export default request
