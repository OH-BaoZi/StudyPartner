/**
 * token 与用户信息存储
 *
 * 迁移自 demo1/src/utils/auth.js —— 关键差异：
 * Web 用 localStorage，小程序没有 localStorage，必须用 uni 同步存储 API。
 */
import { STORAGE_KEYS } from '@/config'

export function getToken() {
  return uni.getStorageSync(STORAGE_KEYS.TOKEN) || ''
}

export function setToken(token) {
  uni.setStorageSync(STORAGE_KEYS.TOKEN, token)
}

export function removeToken() {
  uni.removeStorageSync(STORAGE_KEYS.TOKEN)
  uni.removeStorageSync(STORAGE_KEYS.USER)
  uni.removeStorageSync(STORAGE_KEYS.STUDENT_ID)
}

export function getUser() {
  return uni.getStorageSync(STORAGE_KEYS.USER) || null
}

export function setUser(user) {
  uni.setStorageSync(STORAGE_KEYS.USER, user)
  if (user && user.id) {
    uni.setStorageSync(STORAGE_KEYS.STUDENT_ID, user.id)
  }
}

export function getStudentId() {
  return uni.getStorageSync(STORAGE_KEYS.STUDENT_ID) || ''
}

/** 未登录时统一跳登录页（reLaunch 会清空页面栈，避免用户按返回键回到内页） */
export function redirectToLogin() {
  removeToken()
  uni.reLaunch({ url: '/pages/login/login' })
}
