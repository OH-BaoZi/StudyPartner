// 只在已成功保存学情或学习状态后通知；生成题目、查询和失败请求不触发刷新。
const listeners = new Set()

export function isLearningMutation(url = '', method = '') {
  if (!['post', 'put', 'patch', 'delete'].includes(method.toLowerCase())) return false
  const path = url.split('?')[0].replace(/\/$/, '')
  return (
    /\/api\/learning\/(start|submit|listening\/restart|speaking\/(?:submit|evaluate)|vocabulary\/review-result|(?:grammar|reading|listening|vocabulary)\/submit-free)$/.test(
      path
    ) ||
    /\/api\/diagonsis\/(submit|uploadfile|chat\/answer)$/.test(path) ||
    /\/api\/plan\/(generate|reflect|verify-submission|(?:regenerate|progress|adjust|adjustByAI)\/[^/]+)$/.test(
      path
    ) ||
    (method.toLowerCase() === 'delete' && /\/api\/plan\/[^/]+$/.test(path)) ||
    /\/api\/wrong-questions\/[^/]+\/(repractice|resolve)$/.test(path)
  )
}

export function notifyLearningUpdated() {
  listeners.forEach((listener) => listener())
}

export function subscribeLearningUpdates(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}
