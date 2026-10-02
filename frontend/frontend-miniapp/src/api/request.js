/**
 * 网络请求封装：uni.request 版
 *
 * 迁移自 demo1/src/api/request.js（axios 版）。后端统一返回 Result{code, message, data}。
 *
 * ============ axios 与 uni.request 的 5 个关键差异 ============
 * 1. uni.request 对 401/500 也走 success 分支，不会自动进 fail —— 必须自己判断 statusCode
 * 2. 没有 ElMessage，改用 uni.showToast
 * 3. 没有 vue-router，改用 uni.navigateTo / reLaunch
 * 4. 没有 import.meta.env，配置写在 @/config
 * 5. GET 参数不需要 params，直接放进 data
 * =============================================================
 */
import { BASE_URL, REQUEST_TIMEOUT } from '@/config'
import { getToken, redirectToLogin } from '@/utils/auth'

let isRedirecting = false // 防止多个并发请求同时触发跳登录

function handleUnauthorized(message) {
  if (isRedirecting) return
  isRedirecting = true
  uni.showToast({ title: message || '登录已过期，请重新登录', icon: 'none' })
  setTimeout(() => {
    redirectToLogin()
    isRedirecting = false
  }, 800)
}

export function request(options = {}) {
  const { url, method = 'GET', data = {}, header = {}, showError = true } = options

  return new Promise((resolve, reject) => {
    const token = getToken()

    uni.request({
      url: BASE_URL + url,
      method: method.toUpperCase(),
      data,
      timeout: REQUEST_TIMEOUT,
      header: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...header
      },
      success: (res) => {
        // 差异 1：HTTP 层错误也走 success，必须手动判 statusCode
        if (res.statusCode === 401) {
          handleUnauthorized()
          return reject(new Error('登录已过期'))
        }

        if (res.statusCode < 200 || res.statusCode >= 300) {
          if (showError) {
            uni.showToast({ title: `网络错误 ${res.statusCode}`, icon: 'none' })
          }
          return reject(new Error(`HTTP ${res.statusCode}`))
        }

        // 业务层：Result{code, message, data}
        const body = res.data || {}
        const { code, message, data: payload } = body

        if (code === 200) {
          return resolve(payload)
        }

        if (code === 401) {
          handleUnauthorized(message)
          return reject(new Error(message || '登录已过期'))
        }

        if (showError) {
          uni.showToast({ title: message || '请求失败', icon: 'none' })
        }
        reject(new Error(message || '请求失败'))
      },
      fail: (err) => {
        // 网络不通 / 域名未加白名单 / 超时
        if (showError) {
          uni.showToast({ title: '网络异常，请检查网络连接', icon: 'none' })
        }
        reject(err)
      }
    })
  })
}

export const get = (url, data, options = {}) => request({ url, method: 'GET', data, ...options })

export const post = (url, data, options = {}) => request({ url, method: 'POST', data, ...options })

export const put = (url, data, options = {}) => request({ url, method: 'PUT', data, ...options })

export const del = (url, data, options = {}) => request({ url, method: 'DELETE', data, ...options })

export default request
