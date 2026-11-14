// @vitest-environment jsdom
import { createApp, nextTick, reactive } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Listening from '../Listening.vue'

const mocks = vi.hoisted(() => ({
  years: vi.fn(), materials: vi.fn(), detail: vi.fn(), generate: vi.fn(),
  refresh: vi.fn(), start: vi.fn(), saved: vi.fn(), restart: vi.fn(), submit: vi.fn(), submitFree: vi.fn(),
  markComplete: vi.fn(), error: vi.fn(), learning: null, query: {}
}))
vi.mock('vue-router', () => ({ useRoute: () => ({ query: mocks.query }) }))
vi.mock('@/composables/useLearningProfile', () => ({ useLearningProfile: () => mocks.learning }))
vi.mock('@/stores/modules/student', () => ({ useStudentStore: () => ({ getUserId: 'synthetic' }) }))
vi.mock('@/stores/modules/plan', () => ({ usePlanStore: () => ({ setItemComplete: mocks.markComplete }) }))
vi.mock('@/api/modules/learning', () => ({
  learningAPI: {
    getListeningYears: mocks.years,
    getListeningMaterials: mocks.materials,
    getMaterialDetail: mocks.detail,
    generateListeningQuestions: mocks.generate,
    startTask: mocks.start,
    getTaskResult: mocks.saved,
    restartListeningTask: mocks.restart,
    submitTask: mocks.submit,
    submitFreeListening: mocks.submitFree
  }
}))
vi.mock('element-plus', () => ({ ElMessage: { error: mocks.error, warning: vi.fn(), success: vi.fn() } }))

const material = { id: 31, title: 'CET4 2025年听力', audioUrl: '/audio/cet4/sample.mp3' }
let app, host, play, pause, load
const settle = async () => {
  for (let i = 0; i < 10; i++) await Promise.resolve()
  await nextTick()
}
const mountPage = async () => {
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(Listening)
  app.mount(host)
  await settle()
}
const mountMaterial = async () => {
  await mountPage()
  host.querySelector('.material-item').click()
  await settle()
}

beforeEach(() => {
  vi.resetAllMocks()
  mocks.query = {}
  mocks.learning = reactive({
    profile: { examType: 'CET4' }, states: { profile: 'ready' }, refresh: mocks.refresh
  })
  mocks.refresh.mockResolvedValue()
  mocks.years.mockResolvedValue(['2025'])
  mocks.materials.mockResolvedValue([material])
  mocks.detail.mockResolvedValue({ ...material })
  mocks.generate.mockResolvedValue({ practiceId: 'practice-1', questions: [] })
  mocks.saved.mockResolvedValue(null)
  play = vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue()
  pause = vi.spyOn(HTMLMediaElement.prototype, 'pause').mockImplementation(() => {})
  load = vi.spyOn(HTMLMediaElement.prototype, 'load').mockImplementation(() => {})
  vi.spyOn(console, 'error').mockImplementation(() => {})
})

const taskRound = (practiceId) => ({
  taskId: 17, practiceId,
  material: { ...material, materialId: material.id, mode: 'AI_GENERATED' },
  questions: [{ questionId: 1, stem: 'When does the library open?', options: ['A. Nine', 'B. Ten', 'C. Eleven', 'D. Twelve'] }]
})
const completedRound = () => ({
  ...taskRound('previous-practice'),
  record: { score: 0, correctCount: 0, totalCount: 1, weakPoints: '["时间信息"]', aiFeedback: '请复习时间信息。' },
  evaluation: { details: [] }
})

describe('restarting a completed listening task', () => {
  beforeEach(() => {
    mocks.query = { taskId: '17', slot: 'slot-1', moduleId: 'task-17' }
    mocks.saved.mockResolvedValue(completedRound())
    mocks.restart.mockResolvedValue(taskRound('next-practice'))
    mocks.submit.mockResolvedValue({ record: { score: 100, correctCount: 1, totalCount: 1 }, evaluation: { details: [] } })
  })

  it('loads a completed task as a saved result without calling the ordinary start endpoint', async () => {
    await mountPage()
    expect(host.querySelector('.score-num').textContent).toBe('0')
    expect(host.querySelector('audio').getAttribute('src')).toBe(material.audioUrl)
    expect(host.querySelector('.result-actions button').disabled).toBe(false)
    expect(mocks.start).not.toHaveBeenCalled()
    expect(mocks.restart).not.toHaveBeenCalled()
    expect(mocks.error).not.toHaveBeenCalled()
  })

  it('clears playback, answers, feedback and completion only after a new round is issued, then submits its new id', async () => {
    await mountPage()
    const audio = host.querySelector('audio')
    Object.defineProperty(audio, 'duration', { configurable: true, value: 120 })
    audio.currentTime = 65
    audio.dispatchEvent(new Event('timeupdate'))
    host.querySelector('.player-btn').click()
    await settle()
    expect(host.querySelector('.play-count').textContent).toContain('1 次')
    expect(host.querySelector('.time-display').textContent).toContain('01:05')

    host.querySelector('.result-actions button').click()
    await settle()

    expect(mocks.restart).toHaveBeenCalledExactlyOnceWith({ taskId: 17, practiceId: 'previous-practice' })
    expect(mocks.start).not.toHaveBeenCalled()
    expect(audio.currentTime).toBe(0)
    expect(host.querySelector('.play-count').textContent).toContain('0 次')
    expect(host.querySelector('.time-display').textContent).toContain('00:00')
    expect(host.querySelector('.progress-fill').style.width).toBe('0%')
    expect(host.querySelector('.result-section')).toBeNull()
    expect(host.querySelector('.option-item.selected')).toBeNull()
    expect(host.querySelector('.answered-hint').textContent).toContain('0 / 1')
    expect(host.querySelector('.action-row button').disabled).toBe(true)
    expect(mocks.markComplete).toHaveBeenCalledWith('slot-1', 'task-17', false)

    host.querySelector('.option-item').click()
    await settle()
    host.querySelector('.action-row button').click()
    await settle()
    expect(mocks.submit).toHaveBeenCalledWith(expect.objectContaining({
      taskId: 17, practiceId: 'next-practice', duration: 0, answers: [{ questionId: 1, answer: 'A' }]
    }))
    expect(host.querySelector('.score-num').textContent).toBe('100')
  })

  it('prevents repeated restart requests while the first request is pending', async () => {
    let finishRestart
    mocks.restart.mockImplementationOnce(() => new Promise(resolve => { finishRestart = resolve }))
    await mountPage()
    const retry = host.querySelector('.result-actions button')
    retry.click()
    retry.click()
    await settle()
    expect(retry.disabled).toBe(true)
    expect(retry.textContent).toContain('正在重新开始')
    expect(mocks.restart).toHaveBeenCalledOnce()
    expect(host.querySelector('.result-section')).not.toBeNull()
    finishRestart(taskRound('next-practice'))
    await settle()
    expect(host.querySelector('.questions-section')).not.toBeNull()
  })

  it('preserves the saved result and permits retrying the same request when restarting fails', async () => {
    mocks.restart.mockRejectedValueOnce(new Error('题目生成失败'))
    await mountPage()
    host.querySelector('.result-actions button').click()
    await settle()
    expect(host.querySelector('.score-num').textContent).toBe('0')
    expect(host.querySelector('.result-weak').textContent).toContain('时间信息')
    expect(host.querySelector('.result-actions button').disabled).toBe(false)
    expect(mocks.markComplete).not.toHaveBeenCalled()
    expect(mocks.error).toHaveBeenCalledWith('题目生成失败')
    host.querySelector('.result-actions button').click()
    await settle()
    expect(mocks.restart).toHaveBeenNthCalledWith(2, { taskId: 17, practiceId: 'previous-practice' })
    expect(host.querySelector('.result-section')).toBeNull()
  })

  it('recovers the saved result if another tab completes the task while it is being opened', async () => {
    mocks.saved.mockResolvedValueOnce(null).mockResolvedValueOnce(completedRound())
    mocks.start.mockRejectedValueOnce(Object.assign(new Error('任务已完成，请查看学习记录'), { status: 409 }))
    await mountPage()
    expect(host.querySelector('.result-actions button').textContent).toContain('再做一次')
    expect(mocks.error).not.toHaveBeenCalled()
    expect(mocks.start).toHaveBeenCalledWith(expect.objectContaining({ taskId: 17 }), { skipErrorMessage: true })
  })

  it('does not reopen the task page if the user leaves while restart is pending', async () => {
    let finishRestart
    mocks.restart.mockImplementationOnce(() => new Promise(resolve => { finishRestart = resolve }))
    await mountPage()
    host.querySelector('.result-actions button').click()
    await settle()
    host.querySelector('.content-head a').click()
    await settle()
    finishRestart(taskRound('next-practice'))
    await settle()
    expect(host.querySelector('.materials-list')).not.toBeNull()
    expect(host.querySelector('audio')).toBeNull()
  })
})
afterEach(() => {
  app?.unmount()
  host?.remove()
  vi.restoreAllMocks()
})

describe('listening audio playback', () => {
  it('does not request the current page or allow playback when no audio is associated', async () => {
    mocks.detail.mockResolvedValue({ ...material, audioUrl: '' })
    await mountMaterial()
    expect(host.querySelector('audio').hasAttribute('src')).toBe(false)
    expect(host.querySelector('.player-btn').disabled).toBe(true)
    expect(host.querySelector('[role="alert"]').textContent).toContain('未关联音频')
    expect(play).not.toHaveBeenCalled()
  })

  it('reports missing or unsupported media before the user presses play and permits a retry', async () => {
    await mountMaterial()
    const audio = host.querySelector('audio')
    Object.defineProperty(audio, 'error', { configurable: true, value: { code: 4 } })
    audio.dispatchEvent(new Event('error'))
    await settle()
    expect(host.querySelector('[role="alert"]').textContent).toContain('文件可能缺失')
    const button = host.querySelector('.player-btn')
    expect(button.disabled).toBe(false)
    expect(button.textContent).toContain('重试播放')
    button.click()
    await settle()
    expect(load).toHaveBeenCalledOnce()
    expect(play).toHaveBeenCalledOnce()
    expect(button.textContent).toContain('暂停')
    expect(host.querySelector('[role="alert"]')).toBeNull()
    expect(host.querySelector('.play-count').textContent).toContain('1 次')
  })

  it('keeps failed playback out of the play count and releases the loading state', async () => {
    play.mockRejectedValueOnce(new DOMException('Unsupported source', 'NotSupportedError'))
    await mountMaterial()
    host.querySelector('.player-btn').click()
    await settle()
    expect(host.querySelector('[role="alert"]').textContent).toContain('音频加载失败')
    expect(host.querySelector('.player-btn').disabled).toBe(false)
    expect(host.querySelector('.play-count').textContent).toContain('0 次')
  })

  it('shows a distinct message when the browser blocks playback', async () => {
    play.mockRejectedValueOnce(new DOMException('User gesture required', 'NotAllowedError'))
    await mountMaterial()
    host.querySelector('.player-btn').click()
    await settle()
    expect(host.querySelector('[role="alert"]').textContent).toContain('浏览器阻止了播放')
    expect(host.querySelector('.player-btn').disabled).toBe(false)
  })

  it('stops playback on leaving a material and ignores its pending playback failure', async () => {
    let rejectPlayback
    play.mockImplementationOnce(() => new Promise((resolve, reject) => { rejectPlayback = reject }))
    await mountMaterial()
    host.querySelector('.player-btn').click()
    await settle()
    host.querySelector('.content-head a').click()
    await settle()
    expect(pause).toHaveBeenCalledOnce()
    rejectPlayback(new DOMException('Playback interrupted', 'AbortError'))
    await settle()
    host.querySelector('.material-item').click()
    await settle()
    expect(host.querySelector('[role="alert"]')).toBeNull()
    expect(host.querySelector('.player-btn').disabled).toBe(false)
  })
})

describe('listening availability by learning stage', () => {
  it.each(['PRIMARY', 'JUNIOR'])('shows only the notice for %s and does not load materials or start a task', async (examType) => {
    mocks.learning.profile.examType = examType
    mocks.query.taskId = '17'
    await mountPage()
    expect(host.textContent).toContain('听力训练暂不向小学、初中阶段开放')
    expect(host.querySelector('.materials-list')).toBeNull()
    expect(host.querySelector('audio')).toBeNull()
    expect(mocks.years).not.toHaveBeenCalled()
    expect(mocks.materials).not.toHaveBeenCalled()
    expect(mocks.start).not.toHaveBeenCalled()
    expect(mocks.generate).not.toHaveBeenCalled()
  })

  it.each(['SENIOR', 'CET4', 'CET6'])('keeps training available for %s', async (examType) => {
    mocks.learning.profile.examType = examType
    await mountPage()
    expect(host.querySelector('.material-item')).not.toBeNull()
    expect(host.querySelector('.availability-notice')).toBeNull()
  })

  it('waits for the current learning stage before loading any materials', async () => {
    let finishRefresh
    mocks.refresh.mockImplementationOnce(() => new Promise(resolve => { finishRefresh = resolve }))
    await mountPage()
    expect(host.querySelector('[role="status"]').textContent).toContain('正在加载')
    expect(mocks.years).not.toHaveBeenCalled()
    mocks.learning.profile.examType = 'PRIMARY'
    finishRefresh()
    await settle()
    expect(host.querySelector('.availability-notice')).not.toBeNull()
    expect(mocks.years).not.toHaveBeenCalled()
  })

  it('allows a failed stage lookup to be retried without loading materials prematurely', async () => {
    mocks.learning.states.profile = 'error'
    await mountPage()
    expect(host.querySelector('[role="alert"]').textContent).toContain('学情加载失败')
    expect(mocks.years).not.toHaveBeenCalled()
    mocks.refresh.mockImplementationOnce(async () => { mocks.learning.states.profile = 'ready' })
    host.querySelector('[role="alert"] button').click()
    await settle()
    expect(host.querySelector('.material-item')).not.toBeNull()
  })

  it('stops playback when the current profile switches to a stage below high school', async () => {
    await mountMaterial()
    host.querySelector('.player-btn').click()
    await settle()
    mocks.learning.profile.examType = 'JUNIOR'
    await settle()
    expect(pause).toHaveBeenCalled()
    expect(host.querySelector('audio')).toBeNull()
    expect(host.querySelector('.availability-notice')).not.toBeNull()
  })
})
