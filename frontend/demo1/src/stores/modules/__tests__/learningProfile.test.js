// @vitest-environment jsdom
import { createPinia, disposePinia, setActivePinia } from 'pinia'
import { watch } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useStudentStore } from '../student'
import { useLearningProfileStore } from '../learningProfile'
import { notifyLearningUpdated } from '@/utils/learningUpdates'

const api = vi.hoisted(() => ({
  profile: vi.fn(),
  history: vi.fn(),
  progress: vi.fn(),
  records: vi.fn()
}))
vi.mock('@/api/modules/student', () => ({ studentAPI: {} }))
vi.mock('@/api/modules/diagnosis', () => ({
  diagnosisAPI: { getProfile: api.profile, getHistory: api.history }
}))
vi.mock('@/api/modules/learning', () => ({
  learningAPI: { getActivePlanOverview: api.progress, getRecords: api.records }
}))

const profile = (score, studentId = 'a') => ({ id: 1, studentId, vocabularyScore: score })
const progress = (completed) => ({
  plan: { id: 7, planName: '合成计划' },
  sections: [],
  totalTasks: 4,
  completedTasks: completed,
  overallProgress: completed * 25
})
let pinia, student, store

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  pinia = createPinia()
  setActivePinia(pinia)
  student = useStudentStore()
  student.token = 'synthetic-token'
  student.userInfo = { id: 'a' }
  api.profile.mockResolvedValue(profile(40))
  api.history.mockResolvedValue([profile(40), profile(20)])
  api.progress.mockResolvedValue(progress(1))
  api.records.mockResolvedValue([])
  store = useLearningProfileStore()
})
afterEach(() => {
  disposePinia(pinia)
  localStorage.clear()
})

describe('shared profile and plan synchronization', () => {
  it('deduplicates simultaneous page loads and reads only current profile and plan progress', async () => {
    await Promise.all([store.refresh(), store.refresh(), store.refresh()])
    expect(api.profile).toHaveBeenCalledTimes(1)
    expect(api.progress).toHaveBeenCalledTimes(1)
    expect(api.records).toHaveBeenCalledTimes(1)
    expect(api.records).toHaveBeenCalledWith(
      'a',
      30,
      expect.objectContaining({ signal: expect.any(AbortSignal) })
    )
    expect(api.profile).toHaveBeenCalledWith(
      'a',
      expect.objectContaining({ signal: expect.any(AbortSignal), skipErrorMessage: true })
    )
    expect(store.abilities[0].score).toBe(40)
    expect(api.history).not.toHaveBeenCalled()
    expect(store.progress.overallProgress).toBe(25)
  })

  it('uses the newest zero score and never falls back to historical diagnosis scores', async () => {
    api.profile.mockResolvedValue(profile(80))
    await store.refresh()
    api.profile.mockResolvedValue(profile(0))
    api.history.mockResolvedValue([profile(80), profile(85)])
    await store.refresh()
    expect(store.abilities[0].score).toBe(0)
    expect(api.history).not.toHaveBeenCalled()
    api.profile.mockResolvedValue(null)
    await store.refresh()
    expect(store.profile).toBeNull()
    expect(store.abilities.every((node) => node.score == null)).toBe(true)
  })

  it('uses only current student feedback and refreshes subpoints after a saved practice', async () => {
    api.profile.mockResolvedValue(null)
    api.records.mockResolvedValue([
      { id: 11, studentId: 'a', taskType: 'WRITING', weakPoints: '["句式单一"]' },
      { id: 12, studentId: 'b', taskType: 'WRITING', weakPoints: '["词汇量不足"]' }
    ])
    const release = store.activate()
    await store.refresh()
    expect(store.records.map((record) => record.id)).toEqual([11])
    const writing = () => store.knowledgeBranches.find((branch) => branch.key === 'writingScore')
    expect(writing().points.find((point) => point.label === '句式表达').state).toBe('weakness')
    expect(writing().points.find((point) => point.label === '词汇运用').state).toBe('unknown')
    api.records.mockResolvedValue([
      {
        id: 13,
        studentId: 'a',
        taskType: 'WRITING',
        aiFeedback: '优点：词汇量丰富。不足：篇章衔接不自然。'
      }
    ])
    notifyLearningUpdated()
    await store.refresh()
    expect(writing().points.find((point) => point.label === '词汇运用').state).toBe('strength')
    expect(writing().points.find((point) => point.label === '篇章结构').state).toBe('weakness')
    release()
  })

  it('reloads both ability scores and real task progress after a saved learning result', async () => {
    const release = store.activate()
    await store.refresh()
    api.profile.mockResolvedValue(profile(70))
    api.progress.mockResolvedValue(progress(3))
    notifyLearningUpdated()
    await store.refresh()
    expect(store.abilities[0].score).toBe(70)
    expect(store.progress.overallProgress).toBe(75)
    release()
    notifyLearningUpdated()
    expect(api.profile).toHaveBeenCalledTimes(2)
  })

  it('reads again if a submission finishes while an older snapshot is still loading', async () => {
    let resolveOld
    api.profile
      .mockImplementationOnce(
        () =>
          new Promise((resolve) => {
            resolveOld = resolve
          })
      )
      .mockResolvedValue(profile(85))
    store.activate()
    notifyLearningUpdated()
    // 同时挂载另一处画像视图，也不能丢掉已经排队的补读。
    store.activate()
    resolveOld(profile(40))
    await store.refresh()
    expect(api.profile).toHaveBeenCalledTimes(2)
    expect(store.abilities[0].score).toBe(85)
  })

  it('does not publish an old response after a newer diagnosis has been saved', async () => {
    let resolveOld
    api.profile.mockImplementationOnce(() => new Promise((resolve) => { resolveOld = resolve }))
      .mockResolvedValue(profile(0))
    const observed = []
    const stop = watch(() => store.profile?.vocabularyScore, (score) => observed.push(score), { flush: 'sync' })
    const release = store.activate()
    notifyLearningUpdated()
    resolveOld(profile(80))
    await store.refresh()
    expect(observed).toEqual([0])
    expect(store.abilities[0].score).toBe(0)
    stop()
    release()
  })

  it('rejects stale responses after switching accounts and clears data on logout', async () => {
    let resolveOld, resolveOldRecords
    api.profile.mockImplementationOnce(
      () =>
        new Promise((resolve) => {
          resolveOld = resolve
        })
    )
    api.records.mockImplementationOnce(
      () =>
        new Promise((resolve) => {
          resolveOldRecords = resolve
        })
    )
    const oldRequest = store.refresh()
    const oldSignal = api.profile.mock.calls[0][1].signal
    student.userInfo = { id: 'b' }
    expect(oldSignal.aborted).toBe(true)
    expect(store.profile).toBeNull()
    api.profile.mockResolvedValue(profile(90, 'b'))
    api.records.mockResolvedValue([
      { id: 14, studentId: 'b', taskType: 'READING', weakPoints: ['长难句'] }
    ])
    await store.refresh()
    resolveOld(profile(10, 'a'))
    resolveOldRecords([{ id: 15, studentId: 'a', taskType: 'WRITING', weakPoints: ['句式'] }])
    await oldRequest
    expect(store.profile.studentId).toBe('b')
    expect(store.abilities[0].score).toBe(90)
    expect(store.records.map((record) => record.id)).toEqual([14])
    student.logout()
    expect(store.profile).toBeNull()
    expect(store.progress).toBeNull()
    expect(store.records).toEqual([])
    expect(store.abilities.every((node) => node.score == null)).toBe(true)
  })

  it('retains diagnosis invalidation while the plan page is unmounted and an old read is pending', async () => {
    let resolveOld
    api.profile
      .mockImplementationOnce(
        () =>
          new Promise((resolve) => {
            resolveOld = resolve
          })
      )
      .mockResolvedValue({
        ...profile(91),
        grammarScore: 36,
        readingScore: 74,
        listeningScore: 0,
        writingScore: 82,
        speakingScore: null
      })
    const leavePlan = store.activate()
    leavePlan()
    // 在诊断页保存新画像时，没有任何画像页面处于挂载状态。
    notifyLearningUpdated()
    const leaveAgain = store.activate()
    resolveOld(profile(40))
    await store.refresh()
    expect(api.profile).toHaveBeenCalledTimes(2)
    expect(store.abilities.map((node) => node.score)).toEqual([91, 36, 74, 0, 82, null])
    leaveAgain()
  })

  it('treats missing profile and plan as empty data while preserving failures as errors', async () => {
    api.profile.mockResolvedValue(null)
    api.progress.mockRejectedValue({ status: 404 })
    await store.refresh()
    expect(store.profile).toBeNull()
    expect(store.progress).toBeNull()
    expect(store.states.profile).toBe('ready')
    expect(store.states.progress).toBe('ready')
    api.progress.mockRejectedValue({ status: 503 })
    await store.refresh()
    expect(store.states.progress).toBe('error')
  })

  it('clears stale profile data on failure and keeps the previous sync time', async () => {
    await store.refresh()
    const syncedAt = store.lastSyncedAt
    api.profile.mockRejectedValue(new Error('offline'))
    api.progress.mockRejectedValue({ status: 500 })
    api.records.mockRejectedValue(new Error('offline'))
    await store.refresh()
    expect(store.profile).toBeNull()
    expect(store.abilities[0].score).toBeNull()
    expect(store.progress.completedTasks).toBe(1)
    expect(store.states).toEqual({
      profile: 'error',
      progress: 'error',
      records: 'error'
    })
    expect(store.lastSyncedAt).toBe(syncedAt)
  })

  it('retains the last evidence on a records failure and does not advance the sync timestamp', async () => {
    api.records.mockResolvedValue([
      { id: 16, studentId: 'a', taskType: 'READING', weakPoints: ['细节定位'] }
    ])
    await store.refresh()
    const syncedAt = store.lastSyncedAt
    api.records.mockRejectedValue(new Error('offline'))
    await store.refresh()
    expect(store.states.records).toBe('error')
    expect(store.records[0].id).toBe(16)
    expect(store.lastSyncedAt).toBe(syncedAt)
  })
})
