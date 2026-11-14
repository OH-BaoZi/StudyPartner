// @vitest-environment jsdom
import { createApp, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Writing from '../Writing.vue'

const mocks = vi.hoisted(() => ({
  topic: vi.fn(), verify: vi.fn(), complete: vi.fn(), push: vi.fn(),
  query: { taskName: '' }
}))
vi.mock('vue-router', () => ({ useRoute: () => ({ query: mocks.query }), useRouter: () => ({ push: mocks.push }) }))
vi.mock('@/stores/modules/student', () => ({ useStudentStore: () => ({ getUserId: 'synthetic' }) }))
vi.mock('@/stores/modules/plan', () => ({ usePlanStore: () => ({ setItemComplete: mocks.complete }) }))
vi.mock('@/api/modules/learning', () => ({ learningAPI: { generateWritingTopic: mocks.topic } }))
vi.mock('@/api/modules/plan', () => ({ planAPI: { verifySubmission: mocks.verify } }))

const invitationTask = '完成写作训练（写一封简短邀请函，使用连接词和2种句式）'
const topic = (detail, extra = {}) => ({
  success: true, practiceId: 'server-issued', title: '邀请函练习', detail,
  requirements: ['使用连接词和两种句式'], ...extra
})
let app, host
const settle = async () => {
  for (let i = 0; i < 10; i++) await Promise.resolve()
  await nextTick()
}
const mount = async () => {
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(Writing)
  app.mount(host)
  await settle()
}
const changeTopic = async () => {
  host.querySelector('.regen-btn').click()
  await settle()
}

beforeEach(() => {
  vi.resetAllMocks()
  mocks.query.taskName = invitationTask
  mocks.topic.mockResolvedValue(topic('邀请朋友参加英语角。'))
})
afterEach(() => { app?.unmount(); host?.remove(); vi.restoreAllMocks() })

describe('writing topic regeneration', () => {
  it('keeps invitation writing as an essay even when the task mentions sentence patterns', async () => {
    await mount()
    expect(host.querySelector('textarea').placeholder).toContain('作文')
    expect(host.querySelector('.task-detail').textContent).toContain('英语角')
    const textarea = host.querySelector('textarea')
    textarea.value = 'Dear Tom, I would like to invite you to our English club.'
    textarea.dispatchEvent(new Event('input', { bubbles: true }))
    await nextTick()
    mocks.verify.mockResolvedValue({ completed: false, score: 60 })
    host.querySelector('.submit-btn').click()
    await settle()
    expect(mocks.verify.mock.calls[0][0].get('taskDetail')).toContain('任务模式：SMALL_ESSAY')
  })

  it('supports consecutive changes and sends the previous material on each request', async () => {
    mocks.topic.mockResolvedValueOnce(topic('邀请朋友参加英语角。'))
      .mockResolvedValueOnce(topic('邀请同学参加读书会。'))
      .mockResolvedValueOnce(topic('邀请外教参加校园音乐节。'))
    await mount()
    await changeTopic()
    expect(mocks.topic).toHaveBeenNthCalledWith(2, 'synthetic', invitationTask, '邀请朋友参加英语角。')
    expect(host.querySelector('.task-detail').textContent).toContain('读书会')
    await changeTopic()
    expect(mocks.topic).toHaveBeenNthCalledWith(3, 'synthetic', invitationTask, '邀请同学参加读书会。')
    expect(host.querySelector('.task-detail').textContent).toContain('音乐节')
    expect(host.querySelector('.regen-btn').disabled).toBe(false)
  })

  it('keeps paragraph writing focused on a single paragraph', async () => {
    mocks.query.taskName = 'CET4议论文段落写作'
    mocks.topic.mockResolvedValue(topic('请只写一个议论段落，说明自主学习的方法。', { mode: 'PARAGRAPH' }))
    await mount()
    expect(host.querySelector('textarea').placeholder).toContain('一个完整英文段落')
    expect(host.querySelector('.task-detail').textContent).toContain('只写一个')
  })

  it('retains the current topic on failure, explains the failure and allows another attempt', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    await mount()
    mocks.topic.mockRejectedValueOnce(new Error('network failure'))
    await changeTopic()
    expect(host.querySelector('.task-detail').textContent).toContain('英语角')
    expect(host.querySelector('[role="status"]').textContent).toContain('已保留当前题目')
    expect(host.querySelector('.regen-btn').disabled).toBe(false)
    mocks.topic.mockResolvedValueOnce(topic('邀请同学参加读书会。'))
    await changeTopic()
    expect(host.querySelector('.task-detail').textContent).toContain('读书会')
    expect(host.querySelector('[role="status"]')).toBeNull()
  })

  it('labels the initial local template and replaces it when generation recovers', async () => {
    mocks.topic.mockResolvedValueOnce(topic('备用邀请函题目。', {
      source: 'LOCAL_TEMPLATE', message: 'AI 出题服务暂不可用，已使用本地任务模板'
    }))
    await mount()
    expect(host.querySelector('[role="status"]').textContent).toContain('本地')
    mocks.topic.mockResolvedValueOnce(topic('邀请同学参加读书会。'))
    await changeTopic()
    expect(host.querySelector('.task-detail').textContent).toContain('读书会')
    expect(host.querySelector('[role="status"]')).toBeNull()
  })

  it('does not silently replace a generated topic with a fixed local template', async () => {
    await mount()
    mocks.topic.mockResolvedValueOnce(topic('固定备用题目。', { source: 'LOCAL_TEMPLATE' }))
    await changeTopic()
    expect(host.querySelector('.task-detail').textContent).toContain('英语角')
    expect(host.querySelector('[role="status"]').textContent).toContain('未生成新题')
  })

  it('reports a repeated topic and still allows the next change', async () => {
    await mount()
    await changeTopic()
    expect(host.querySelector('[role="status"]').textContent).toContain('相同题目')
    mocks.topic.mockResolvedValueOnce(topic('邀请同学参加读书会。'))
    await changeTopic()
    expect(host.querySelector('.task-detail').textContent).toContain('读书会')
    expect(mocks.topic).toHaveBeenCalledTimes(3)
  })

  it('prevents overlapping generation and assessment while a topic request is pending', async () => {
    await mount()
    let resolveTopic
    mocks.topic.mockImplementationOnce(() => new Promise(resolve => { resolveTopic = resolve }))
    await changeTopic()
    const button = host.querySelector('.regen-btn')
    expect(button.disabled).toBe(true)
    expect(button.textContent).toContain('出题中')
    button.dispatchEvent(new MouseEvent('click', { bubbles: true }))
    await settle()
    expect(mocks.topic).toHaveBeenCalledTimes(2)
    resolveTopic(topic('邀请同学参加读书会。'))
    await settle()
    expect(button.disabled).toBe(false)
  })

  it('clears the old assessment when a new topic is displayed and preserves the draft', async () => {
    await mount()
    const textarea = host.querySelector('textarea')
    textarea.value = 'Dear Tom, I would like to invite you to our English club.'
    textarea.dispatchEvent(new Event('input', { bubbles: true }))
    await nextTick()
    mocks.verify.mockResolvedValue({ completed: false, score: 60, feedback: '旧题评估' })
    host.querySelector('.submit-btn').click()
    await settle()
    expect(host.querySelector('.result-panel')).not.toBeNull()
    mocks.topic.mockResolvedValueOnce(topic('邀请同学参加读书会。'))
    await changeTopic()
    expect(host.querySelector('.result-panel')).toBeNull()
    expect(textarea.value).toContain('Dear Tom')
  })
})
