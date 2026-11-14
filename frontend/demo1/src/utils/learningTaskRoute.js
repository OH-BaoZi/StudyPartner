const categoryRoutes = {
  vocab: '/learning/vocabulary',
  listen: '/learning/listening',
  speak: '/learning/speaking',
  read: '/learning/reading',
  grammar: '/learning/grammar',
  write: '/learning/writing'
}

// 首页和学习中心共用任务跳转，携带服务端任务身份。
/**
 * @param {{ category: string, taskId?: number, taskType?: string, moduleId?: string | number, slotId?: string, name?: string, duration?: number }} task
 * @returns {import('vue-router').RouteLocationRaw | null}
 */
export function learningTaskRoute(task) {
  const path = (task.taskType === 'TRANSLATION' || task.moduleId === 'w5') ? '/learning/translation' : categoryRoutes[task.category]
  if (!path) return null
  const query = /** @type {import('vue-router').LocationQueryRaw} */ ({})
  if (task.taskId) query.taskId = task.taskId
  if (task.slotId) query.slot = task.slotId
  if (task.moduleId) query.moduleId = task.moduleId
  if (task.name) query.taskName = task.name
  if (task.duration) query.duration = task.duration
  return { path, query }
}
