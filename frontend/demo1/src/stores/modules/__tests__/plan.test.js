// @vitest-environment jsdom
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, afterEach, describe, expect, it, vi } from 'vitest'
import { useStudentStore } from '../student'
import { usePlanStore } from '../plan'

const mocks = vi.hoisted(() => ({ today: vi.fn(), tasks: vi.fn() }))
vi.mock('@/api/modules/plan', () => ({ planAPI: { getTodayPlan: mocks.today } }))
vi.mock('@/api/modules/learning', () => ({ learningAPI: { getTodayTasks: mocks.tasks } }))
vi.mock('@/api/modules/student', () => ({ studentAPI: {} }))
const plan = (id, studentId = 'a') => ({ id, studentId })
const tasks = (status = 'PENDING', id = 11, recordedMinutes = 0) => ({ recordedMinutes, tasks: [{
  id, taskType: 'VOCABULARY', taskTitle: '复数专项', estimatedMinutes: 10, status,
  taskData: JSON.stringify({ time: '08:15' })
}] })
let store, student
const settle = async () => { for (let i = 0; i < 10; i++) await Promise.resolve() }
beforeEach(() => {
  localStorage.clear()
  vi.resetAllMocks()
  vi.useFakeTimers()
  vi.setSystemTime(new Date(2026, 10, 13, 0, 15))
  setActivePinia(createPinia())
  student = useStudentStore()
  student.userInfo = { id: 'a' }
  store = usePlanStore()
  mocks.today.mockResolvedValue(plan(1))
  mocks.tasks.mockResolvedValue(tasks())
})
afterEach(() => { store.$dispose(); vi.useRealTimers(); localStorage.clear() })
const first = () => store.timeSlots.find(slot => slot.items.length)

describe('server plan completion and request ordering', () => {
  it('refreshes persisted tasks across midnight and clears yesterday immediately', async () => {
    mocks.tasks.mockResolvedValueOnce(tasks('COMPLETED', 11, 3))
    await store.loadTodayPlan('a')
    expect(store.completedCount).toBe(1)
    expect(store.completedDuration).toBe(3)
    vi.setSystemTime(new Date(2026, 10, 14, 0, 0))
    vi.advanceTimersByTime(30000)
    expect(store.completedCount).toBe(0)
    await settle()
    expect(first().items[0].status).toBe('PENDING')
    expect(store.completedDuration).toBe(0)
  })
  it('cannot complete by checking locally; refreshes only server completion and real duration', async () => {
    await store.loadTodayPlan('a')
    expect(first().label).toBe('08:15')
    expect(first().items[0].taskId).toBe(11)
    store.toggleItemComplete(first().id, 'task-11')
    await store.setItemComplete(first().id, 'task-11')
    expect(store.completedCount).toBe(0)
    expect(localStorage.length).toBe(0)
    mocks.tasks.mockResolvedValueOnce(tasks('COMPLETED', 11, 2))
    await store.setItemComplete(first().id, 'task-11')
    expect(store.completedCount).toBe(1)
    expect(store.completedDuration).toBe(2)
    student.logout()
    expect(store.currentPlan).toBeNull()
    expect(store.totalTasks).toBe(0)
    expect(store.completedDuration).toBe(0)
  })
  it('ignores old browser completion keys', async () => {
    localStorage.setItem('plan:completed:2026-11-13', JSON.stringify(['time-08:15|v1']))
    await store.loadTodayPlan('a')
    expect(store.completedCount).toBe(0)
  })
  it('ignores both old plan and task responses after account switch', async () => {
    let resolveA, resolveTasks
    mocks.today.mockImplementationOnce(() => new Promise(resolve => { resolveA = resolve }))
    mocks.tasks.mockImplementationOnce(() => new Promise(resolve => { resolveTasks = resolve }))
    const pending = store.loadTodayPlan('a')
    student.userInfo = { id: 'b' }
    mocks.today.mockResolvedValueOnce(plan(2, 'b'))
    mocks.tasks.mockResolvedValueOnce(tasks('PENDING', 22))
    await store.loadTodayPlan('b')
    resolveA(plan(1))
    resolveTasks(tasks('COMPLETED', 11, 99))
    await pending
    expect(store.currentPlan.id).toBe(2)
    expect(first().items[0].taskId).toBe(22)
    expect(store.completedCount).toBe(0)
    expect(store.completedDuration).toBe(0)
  })
})
