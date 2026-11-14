// @vitest-environment jsdom
import { createApp, h, nextTick } from 'vue'
import { createPinia, disposePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import KnowledgeGraph from '../KnowledgeGraph.vue'
import { useStudentStore } from '@/stores/modules/student'
import { useLearningProfileStore } from '@/stores/modules/learningProfile'
import { notifyLearningUpdated } from '@/utils/learningUpdates'
import { ABILITY_DIMENSIONS, abilityNodeColor } from '@/utils/abilityProfile'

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
const studentProfile = () => ({
  id: 1,
  studentId: 'synthetic',
  examType: 'CET4',
  targetScore: 500,
  vocabularyScore: 0,
  grammarScore: 45,
  readingScore: 100,
  listeningScore: 70,
  writingScore: 60,
  speakingScore: null,
  weaknesses: '["长难句"]',
  diagnosedAt: '2026-11-13T12:00:00'
})
const planProgress = () => ({
  plan: { id: 1, planName: '合成学习计划' },
  totalTasks: 4,
  completedTasks: 1,
  overallProgress: 25,
  sections: [
    { taskType: 'GRAMMAR', totalCount: 2, completedCount: 1 },
    { taskType: 'WRITING', totalCount: 1, completedCount: 0 },
    { taskType: 'TRANSLATION', totalCount: 1, completedCount: 0 }
  ]
})
let app, host, pinia, store
const settle = async () => {
  for (let i = 0; i < 10; i++) await Promise.resolve()
  await nextTick()
}
const click = (element) => element.dispatchEvent(new MouseEvent('click', { bubbles: true }))
const mount = async () => {
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(KnowledgeGraph)
  app.use(pinia)
  app.component('RouterLink', {
    props: { to: { type: String, default: '' } },
    render() {
      return h('a', { href: this.to }, this.$slots.default?.())
    }
  })
  app.mount(host)
  await settle()
}
beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  pinia = createPinia()
  const student = useStudentStore(pinia)
  student.token = 'synthetic-token'
  student.userInfo = { id: 'synthetic', nickname: '合成同学' }
  store = useLearningProfileStore(pinia)
  api.profile.mockResolvedValue(studentProfile())
  api.history.mockResolvedValue([])
  api.progress.mockResolvedValue(planProgress())
  api.records.mockResolvedValue([
    {
      id: 21,
      studentId: 'synthetic',
      taskType: 'WRITING',
      createdAt: '2026-11-13T13:00:00',
      aiFeedback: '优点：词汇量丰富。不足：句式单一。建议：多练习复合句。'
    }
  ])
})
afterEach(() => {
  app?.unmount()
  host?.remove()
  disposePinia(pinia)
  localStorage.clear()
})

describe('personal knowledge graph', () => {
  it('renders the six profile scores with real shades, distinct missing scores and independent plan progress', async () => {
    await mount()
    expect(host.querySelectorAll('.ability-node')).toHaveLength(6)
    expect(host.querySelector('[data-ability="vocabularyScore"] .node-score').textContent).toBe(
      '0%'
    )
    expect(
      host.querySelector('[data-ability="vocabularyScore"] .node-body').getAttribute('fill')
    ).toBe(abilityNodeColor(0, ABILITY_DIMENSIONS[0]))
    expect(
      host.querySelector('[data-ability="readingScore"] .node-body').getAttribute('fill')
    ).toBe(abilityNodeColor(100, ABILITY_DIMENSIONS[2]))
    expect(
      host.querySelector('[data-ability="speakingScore"]').getAttribute('aria-label')
    ).toContain('未评估')
    expect(host.querySelector('.stats-row').textContent).toContain('5 / 6')
    expect(host.querySelector('.learning-progress').textContent).toContain(
      '已完成 1 / 4 项计划任务'
    )
    expect(host.querySelector('[role="progressbar"]').getAttribute('aria-valuenow')).toBe('25')
    expect(host.querySelector('.profile-summary').textContent).toContain('500')
    expect(host.textContent).not.toContain('AI 同步图谱')
  })

  it('opens dimension analysis using keyboard and displays specific writing strengths and weaknesses', async () => {
    await mount()
    host
      .querySelector('[data-ability="grammarScore"]')
      .dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }))
    await nextTick()
    expect(host.querySelector('.ability-detail h2').textContent).toBe('语法分析')
    host
      .querySelector('[data-ability="writingScore"]')
      .dispatchEvent(new MouseEvent('click', { bubbles: true }))
    await nextTick()
    const detail = host.querySelector('.ability-detail')
    expect(detail.querySelector('h2').textContent).toBe('写作分析')
    expect(detail.querySelector('.strengths').textContent).toContain('词汇运用')
    expect(detail.querySelector('.strengths').textContent).toContain('词汇量丰富')
    expect(detail.querySelector('.weaknesses').textContent).toContain('句式表达')
    expect(detail.querySelector('.weaknesses').textContent).toContain('句式单一')
    expect(detail.textContent).toContain('学习记录 #21')
    expect(detail.textContent).not.toContain('多练习复合句')
    expect(detail.querySelector('.detail-score')).toBeNull()
    expect(detail.querySelector('.dimension-progress')).toBeNull()
  })

  it('expands all knowledge branches and links subpoint selection to its own feedback', async () => {
    await mount()
    expect(host.querySelectorAll('[data-branch]')).toHaveLength(6)
    expect(host.querySelectorAll('[data-knowledge-point]')).toHaveLength(26)
    const sentence = host.querySelector('[data-knowledge-point="writingScore:sentence"]')
    expect(sentence.textContent).toContain('待加强')
    click(sentence)
    await nextTick()
    expect(sentence.getAttribute('aria-pressed')).toBe('true')
    expect(host.querySelector('.ability-detail h2').textContent).toBe('写作 · 句式表达')
    expect(host.querySelector('.ability-detail .weaknesses').textContent).toContain('句式单一')
    expect(host.querySelector('.ability-detail .strengths').textContent).not.toContain('词汇量丰富')
    host.querySelector('.back-to-dimension').click()
    await nextTick()
    expect(host.querySelector('.ability-detail h2').textContent).toBe('写作分析')
    expect(host.querySelector('.ability-detail .strengths').textContent).toContain('词汇量丰富')

    click(host.querySelector('[data-knowledge-point="readingScore:sentence"]'))
    await nextTick()
    expect(host.querySelector('.ability-detail h2').textContent).toBe('阅读 · 长难句理解')
    expect(host.querySelector('.ability-detail .weaknesses').textContent).toContain('长难句')
    host.querySelector('[data-dimension="listeningScore"]').click()
    await nextTick()
    expect(host.querySelector('.ability-detail h2').textContent).toBe('听力分析')
    expect(host.querySelector('.back-to-dimension')).toBeNull()
  })

  it('updates a selected node and its progress when a learning result is saved', async () => {
    await mount()
    const before = host
      .querySelector('[data-ability="vocabularyScore"] .node-body')
      .getAttribute('fill')
    api.profile.mockResolvedValue({ ...studentProfile(), vocabularyScore: 80 })
    api.progress.mockResolvedValue({ ...planProgress(), completedTasks: 3, overallProgress: 75 })
    api.records.mockResolvedValue([
      {
        id: 22,
        studentId: 'synthetic',
        taskType: 'VOCABULARY',
        aiFeedback: '优点：词汇量丰富。不足：固定搭配不熟悉。'
      }
    ])
    notifyLearningUpdated()
    await store.refresh()
    await nextTick()
    expect(
      host.querySelector('[data-ability="vocabularyScore"] .node-body').getAttribute('fill')
    ).not.toBe(before)
    expect(host.querySelector('.ability-detail .strengths').textContent).toContain('词汇量丰富')
    expect(
      host.querySelector('[data-knowledge-point="vocabularyScore:collocation"]').textContent
    ).toContain('待加强')
    expect(host.querySelector('[role="progressbar"]').getAttribute('aria-valuenow')).toBe('75')
  })

  it('shows neutral unassessed nodes and onboarding for a new student', async () => {
    api.profile.mockResolvedValue(null)
    api.progress.mockRejectedValue({ status: 404 })
    await mount()
    expect(host.querySelector('.profile-empty').textContent).toContain('还没有个人画像')
    expect(host.querySelectorAll('.ability-node.unknown')).toHaveLength(6)
    expect(host.querySelector('.learning-progress').textContent).toContain('还没有生效的学习计划')
    expect(host.querySelector('[role="progressbar"]')).toBeNull()
    expect(
      host.querySelector('[data-knowledge-point="writingScore:sentence"]').textContent
    ).toContain('待加强')
  })

  it('keeps unsupported subpoints unassessed and renders feedback as text', async () => {
    api.records.mockResolvedValue([
      {
        id: 23,
        studentId: 'synthetic',
        taskType: 'WRITING',
        weakPoints: ['句式单一 <img src=x onerror=alert(1)>']
      }
    ])
    await mount()
    click(host.querySelector('[data-knowledge-point="writingScore:sentence"]'))
    await nextTick()
    expect(host.querySelector('.ability-detail .weaknesses').textContent).toContain(
      '<img src=x onerror=alert(1)>'
    )
    expect(host.querySelector('.ability-detail img')).toBeNull()
    click(host.querySelector('[data-knowledge-point="writingScore:argument"]'))
    await nextTick()
    expect(host.querySelector('.ability-detail .unknown-note').textContent).toContain(
      '根据实际反馈更新'
    )
    expect(
      host.querySelector('[data-knowledge-point="writingScore:argument"]').textContent
    ).toContain('待评估')
  })

  it('shows a feedback sync error while retaining existing evidence', async () => {
    await mount()
    api.records.mockRejectedValue(new Error('offline'))
    await store.refresh()
    host.querySelector('[data-dimension="writingScore"]').click()
    await nextTick()
    expect(host.querySelector('.ability-detail [role="alert"]').textContent).toContain(
      '练习反馈同步失败'
    )
    expect(host.querySelector('.ability-detail .weaknesses').textContent).toContain('句式单一')
    expect(host.querySelector('.sync-bar').textContent).toContain('部分数据同步失败')
  })

  it('reports sync failure without presenting an old profile as current scores', async () => {
    await mount()
    api.profile.mockRejectedValue(new Error('offline'))
    api.progress.mockRejectedValue({ status: 500 })
    host.querySelector('.sync-bar button').click()
    await store.refresh()
    await nextTick()
    expect(host.querySelector('[role="alert"]').textContent).toContain('最新个人画像加载失败')
    expect(host.querySelector('[data-ability="readingScore"]')).toBeNull()
    expect(host.querySelector('.sync-bar').textContent).not.toContain('最近同步')
  })
})
