import { describe, expect, it } from 'vitest'
import { localDateKey, todayPlanTasks } from '../planCalendar'

const data = {
  weeklyPlans: [
    { week: 1, tasks: [{ day: '周一', detail: '第一周周一' }, { day: '周五', detail: '第一周周五' }] },
    { week: 2, tasks: [{ day: '周一', detail: '第二周周一' }, { day: '周五', detail: '第二周周五' }] }
  ]
}
const plan = { startDate: '2026-11-13', endDate: '2026-11-20' }

describe('plan calendar', () => {
  it('selects weekday and calendar week from the start date', () => {
    expect(todayPlanTasks(data, plan, new Date(2026, 10, 13)).map(t => t.detail)).toEqual(['第一周周五'])
    expect(todayPlanTasks(data, plan, new Date(2026, 10, 16)).map(t => t.detail)).toEqual(['第二周周一'])
    expect(todayPlanTasks(data, plan, new Date(2026, 10, 20)).map(t => t.detail)).toEqual(['第二周周五'])
  })
  it('returns no tasks before start, after end, or on a day without scheduled work', () => {
    for (const day of [12, 14, 21]) expect(todayPlanTasks(data, plan, new Date(2026, 10, day))).toEqual([])
  })
  it('uses local calendar dates and keeps undated legacy tasks readable', () => {
    expect(localDateKey(new Date(2026, 10, 13, 0, 15))).toBe('2026-11-13')
    expect(todayPlanTasks({ tasks: [{ detail: '词汇' }] }, {}, new Date(2026, 10, 13))).toHaveLength(1)
  })
})
