/** 以计划开始日所在的周一为第一周；日期使用本地日历，避免UTC跨日。 */
export const localDateKey = (date = new Date()) =>
  `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`

const dayNumber = (value: string) => {
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value || '')
  if (!match) return NaN
  return Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3])) / 86400000
}

export function todayPlanTasks(data: any, plan: any, date = new Date()): any[] {
  const today = dayNumber(localDateKey(date))
  const start = dayNumber(plan.startDate || data.startDate)
  const end = dayNumber(plan.endDate || data.endDate)
  if ((Number.isFinite(start) && today < start) || (Number.isFinite(end) && today > end)) return []
  if (Array.isArray(data.schedule)) return data.schedule
  if (Array.isArray(data.weeklyPlans)) {
    const startWeekday = new Date(start * 86400000).getUTCDay()
    const monday = start - (startWeekday + 6) % 7
    const week = Number.isFinite(start) ? Math.floor((today - monday) / 7) + 1 : 1
    const current = data.weeklyPlans.find((value: any, index: number) => Number(value.week ?? index + 1) === week)
    const day = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][date.getDay()]
    return (Array.isArray(current?.tasks) ? current.tasks : []).filter((task: any) =>
      !task.day || task.day === day || (task.day === '周天' && day === '周日'))
  }
  return Array.isArray(data.tasks) ? data.tasks : []
}

/** 只按任务业务内容区分版本，画像快照/流程阶段更新不会抹掉当日完成记录。 */
export function planTaskVersion(data: any): string {
  const text = JSON.stringify(data.schedule || data.weeklyPlans || data.tasks || [], (key, value) =>
    key === 'recommendationEvidence' ? undefined : value)
  let hash = 2166136261
  for (let i = 0; i < text.length; i++) hash = Math.imul(hash ^ text.charCodeAt(i), 16777619)
  return (hash >>> 0).toString(16)
}
