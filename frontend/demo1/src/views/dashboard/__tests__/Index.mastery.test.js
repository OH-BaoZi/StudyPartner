// @vitest-environment jsdom
import { createApp, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Dashboard from '../Index.vue'

const api = vi.hoisted(() => ({
  nodes: vi.fn(), mastery: vi.fn(), navigate: vi.fn(), stats: vi.fn()
}))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: api.navigate }) }))
vi.mock('@/stores/modules/student', () => ({
  useStudentStore: () => ({ isLoggedIn: true, getUserId: 'synthetic' })
}))
vi.mock('@/stores/modules/incentive', () => ({
  useIncentiveStore: () => ({ fetchPoints: vi.fn(), fetchMyGroups: vi.fn(), myGroups: [] })
}))
vi.mock('@/stores/modules/plan', () => ({
  usePlanStore: () => ({ timeSlots: [], loadTodayPlan: vi.fn() })
}))
vi.mock('@/api/modules/knowledgeGraph', () => ({
  kgAPI: { getAll: api.nodes, getMastery: api.mastery }
}))
vi.mock('@/api/modules/learning', () => ({ learningAPI: { getStats: api.stats } }))
vi.mock('@/api/modules/wrongQuestions', () => ({
  wrongQuestionsAPI: {
    dueSummary: vi.fn().mockResolvedValue({}),
    unresolvedCount: vi.fn().mockResolvedValue({ count: 0 })
  }
}))

const record = (overrides = {}) => ({
  knowledgeId: 'KG_VOCAB_PLURAL', masteryLevel: 0, attemptCount: 1, correctCount: 0,
  ...overrides
})
let app, host
const settle = async () => {
  for (let i = 0; i < 10; i++) await Promise.resolve()
  await nextTick()
}
const mount = async () => {
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(Dashboard)
  app.config.globalProperties.$router = { push: api.navigate }
  app.directive('reveal', {})
  app.mount(host)
  await settle()
}
beforeEach(() => {
  vi.clearAllMocks()
  api.nodes.mockResolvedValue([
    { knowledgeId: 'KG_013', knowledgeName: '合成知识点甲' },
    { knowledgeId: 'KG_001', knowledgeName: '合成知识点乙' },
    { knowledgeId: 'KG_VOCAB_PLURAL', knowledgeName: '名词复数' }
  ])
  api.mastery.mockResolvedValue([
    record({ knowledgeId: 'KG_013' }), record({ knowledgeId: 'KG_001' }), record()
  ])
  api.stats.mockResolvedValue({})
})
afterEach(() => {
  app?.unmount()
  host?.remove()
  vi.restoreAllMocks()
})

describe('首页薄弱项展示', () => {
  it('按真实响应形状显示名称、零分和答题依据，保留错题本入口', async () => {
    await mount()
    const panel = host.querySelector('.weak-panel')
    expect([...panel.querySelectorAll('.weak-name')].map((node) => node.textContent))
      .toEqual(['合成知识点甲', '合成知识点乙', '名词复数'])
    expect(panel.textContent).not.toMatch(/KG_013|KG_001|KG_VOCAB_PLURAL/)
    expect(panel.querySelectorAll('.weak-mastery b')).toHaveLength(3)
    expect(panel.querySelector('.weak-mastery').textContent).toContain('0%')
    expect(panel.querySelector('.weak-evidence').textContent).toMatch(/已练 1 题\s*·\s*答对 0 题/)
    expect(panel.querySelectorAll('.weak-sample-note')).toHaveLength(3)
    expect(panel.querySelector('.weak-sample-note').textContent).toContain('练习不足 5 题，仅供参考')
    expect(api.mastery).toHaveBeenCalledWith('synthetic')
    panel.querySelector('.meeko-link').click()
    expect(api.navigate).toHaveBeenCalledWith('/learning/wrong-questions')
  })

  it('已练项目都达到阈值时显示无薄弱项，不将其补入前三项', async () => {
    api.mastery.mockResolvedValue([record({ masteryLevel: 60 }), record({ masteryLevel: 95 })])
    await mount()
    expect(host.querySelector('.weak-item')).toBeNull()
    expect(host.querySelector('.weak-panel .panel-empty').textContent)
      .toContain('暂无掌握度低于 60% 的项目')
    expect(host.querySelector('.incentive-row').textContent).toContain('78%')
  })

  it('尚无有效练习记录时提示积累数据，平均掌握度也保持未知', async () => {
    api.mastery.mockResolvedValue([record({ attemptCount: 0 }), record({ masteryLevel: null })])
    await mount()
    expect(host.querySelector('.weak-panel .panel-empty').textContent)
      .toContain('有答题依据的补强项')
    expect(host.querySelector('.weak-panel').textContent).not.toContain('0%')
    const average = [...host.querySelectorAll('.incentive-item')]
      .find((node) => node.textContent.includes('平均掌握度'))
    expect(average.querySelector('.incentive-value').textContent).toBe('—')
  })

  it('缺少名称或答对数时显示待补充信息，练习达到 5 题时取消题量提示', async () => {
    api.nodes.mockResolvedValue([])
    api.mastery.mockResolvedValue([record({ correctCount: null, attemptCount: 5 })])
    await mount()
    expect(host.querySelector('.weak-name').textContent).toBe('知识点名称待补充')
    expect(host.querySelector('.weak-evidence').textContent).toContain('答对数待补充')
    expect(host.querySelector('.weak-sample-note')).toBeNull()
  })

  it('请求期间和失败时显示真实状态，重试后恢复名称及答题依据', async () => {
    let rejectMastery
    vi.spyOn(console, 'error').mockImplementation(() => {})
    api.mastery.mockImplementationOnce(() => new Promise((_resolve, reject) => {
      rejectMastery = reject
    }))
    await mount()
    expect(host.querySelector('.weak-panel .panel-status').textContent).toContain('正在加载')
    rejectMastery(new Error('synthetic failure'))
    await settle()
    expect(host.querySelector('.weak-panel .is-error').textContent).toBe('薄弱项加载失败')
    expect(host.querySelector('.weak-panel .panel-empty')).toBeNull()
    host.querySelector('.dashboard-alert button').click()
    await settle()
    expect(host.querySelector('.weak-name').textContent).toBe('合成知识点甲')
    expect(host.querySelector('.dashboard-alert')).toBeNull()
  })
})
