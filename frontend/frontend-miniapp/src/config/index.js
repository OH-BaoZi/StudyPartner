/**
 * 全局配置
 *
 * 注意：小程序端 import.meta.env 不可用，因此这里写常量。
 * 上线前把 BASE_URL 换成备案的 HTTPS 域名，并在小程序后台配置 request 合法域名。
 */

// 本地开发：微信开发者工具需勾选「不校验合法域名」（manifest 里 urlCheck: false 已开）
// 真机调试 / 体验版必须换成可公网访问的 HTTPS 域名
export const BASE_URL = 'http://localhost:8080'

// 备用：切到线上时改成你的备案域名，例如 'https://api.your-domain.com'
export const PROD_BASE_URL = ''

/** 是否新用户（wx-login 返回）——用于冷启动引导 */
export const STORAGE_KEYS = {
  TOKEN: 'sht_token',
  USER: 'sht_user',
  STUDENT_ID: 'sht_student_id'
}

/** AI 接口较慢，超时设置为 120s（与 Web 端 demo1 的 axios timeout 保持一致） */
export const REQUEST_TIMEOUT = 120000
