// @vitest-environment jsdom
import { createApp, h, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Report from '../Report.vue'

const api = vi.hoisted(() => ({ getReport: vi.fn(), analyzeReport: vi.fn() }))
vi.mock('@/api/modules/learning', () => ({ learningAPI: api }))
vi.mock('@/stores/modules/student', () => ({ useStudentStore: () => ({ isLoggedIn: true, getUserId: 'synthetic-student' }) }))

let app, host
const settle = async () => { for (let i = 0; i < 8; i++) await Promise.resolve(); await nextTick() }
const fixture = (count = 4) => ({
  period: 'ALL',
  title: '总体学习报告',
  startDate: '2026-10-01',
  endDate: '2026-11-12', generatedAt: '2026-11-12T15:00:00', mode: 'DATA',
  notice: '没有记录的方面暂无足够依据', summary: '总体学习结论',
  statistics: { recordCount: count, scoredCount: count, averageScore: count ? 50 : null, durationMinutes: count * 10,
    studyDays: count ? 1 : 0, correctCount: 0, totalCount: 0, accuracyRate: null,
    types: count ? [{ taskType: 'GRAMMAR', label: '语法', count, averageScore: 50 }] : [] },
  sections: [
    { key: 'engagement', title: '学习投入', content: `累计保存了 ${count} 次练习`, evidenceIds: [] },
    { key: 'performance', title: '近期表现', content: '没有评分时不推断表现', evidenceIds: [] },
    { key: 'problems', title: '当前最值得解决的问题', content: '关系词选择', evidenceIds: count ? [11] : [] },
    { key: 'nextSteps', title: '下一阶段学习建议', content: '先复盘，再完成新题', evidenceIds: [] }
  ],
  evidence: count ? [{ recordId: 11, taskType: 'GRAMMAR', label: '语法', recordedAt: '2026-11-12T10:00:00', score: 0,
    correctCount: 0, totalCount: 4, weakPoints: ['关系词选择'], feedback: '<img src=x onerror=alert(1)>' }] : [],
  activity: [{ date: '2026-11', count }],
  diagnosisHistory: count ? [
    { id: 1, grammarScore: 40, vocabularyScore: null, diagnosedAt: '2026-11-12T09:00:00', source: 'EXAM' },
    { id: 2, grammarScore: 60, vocabularyScore: null, diagnosedAt: '2026-11-12T10:00:00', source: 'TASK' }
  ] : []
})
const mount = async () => {
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(Report)
  app.component('RouterLink', { props: { to: { type: String, default: '' } }, render() { return h('a', { href: this.to }, this.$slots.default?.()) } })
  app.mount(host)
  await settle()
}

beforeEach(() => {
  vi.clearAllMocks()
  api.getReport.mockResolvedValue(fixture())
  Object.defineProperty(HTMLElement.prototype, 'scrollIntoView', { configurable: true, value: vi.fn() })
})
afterEach(() => { app?.unmount(); host?.remove(); delete HTMLElement.prototype.scrollIntoView; vi.restoreAllMocks() })

describe('overall report and grounded narrative', () => {
  it('loads overall data directly, keeps chart switching and omits period selection', async () => {
    await mount()
    expect(api.getReport).toHaveBeenCalledWith('ALL', expect.any(AbortSignal))
    expect(api.getReport).toHaveBeenCalledTimes(1)
    expect(host.querySelector('.overview-cards').textContent).toContain('练习记录')
    expect(host.querySelector('.narrative-meta').textContent).toContain('4 次练习')
    expect(host.querySelector('.period-switch')).toBeNull()
    expect(host.querySelector('.overall-trend')).toBeNull()
    expect(host.querySelector('#narrative-title').textContent).toBe('总体学习报告')
    expect(host.querySelector('.activity-title').textContent).toBe('每月练习记录')
    expect(host.querySelector('.delta-card').textContent).toContain('暂无依据')
    expect(host.querySelector('.growth-chart-head h3').textContent).toBe('六维能力变化趋势')
    expect(host.querySelectorAll('[data-dimension="grammarScore"] circle')).toHaveLength(2)
    expect(host.querySelector('[data-dimension="grammarScore"] polyline')).not.toBeNull()
    expect(host.querySelectorAll('[data-dimension="vocabularyScore"] circle')).toHaveLength(0)
    host.querySelectorAll('.chart-type-switch button')[1].click()
    await settle()
    expect(host.querySelector('.snapshot-picker select').value).toBe('0')
    expect(host.querySelector('.snapshot-picker option').textContent).toContain('最新 · 2026-11-12 10:00')
    expect(host.querySelector('.comparison-value.missing').textContent).toContain('未记录')
    host.querySelectorAll('.chart-type-switch button')[0].click()
    await settle()
    expect(host.querySelector('[data-dimension="grammarScore"] polyline')).not.toBeNull()
    expect(api.getReport).toHaveBeenCalledTimes(1)
  })

  it('keeps the line chart visible for one snapshot without inventing a trend', async () => {
    const report = fixture()
    report.diagnosisHistory = report.diagnosisHistory.slice(-1)
    api.getReport.mockResolvedValue(report)
    await mount()
    expect(api.getReport).toHaveBeenLastCalledWith('ALL', expect.any(AbortSignal))
    expect(host.querySelector('#growth-trend-chart svg')).not.toBeNull()
    expect(host.querySelectorAll('[data-dimension="grammarScore"] circle')).toHaveLength(1)
    expect(host.querySelector('.growth-chart polyline')).toBeNull()
    expect(host.querySelector('.single-snapshot-note').textContent).toContain('本期只有 1 次学情记录')
    expect(host.querySelectorAll('.delta-card')[1].textContent).toContain('待对比')
    expect(host.querySelector('#narrative-title').textContent).toBe('总体学习报告')
  })

  it('supports individual dimensions and explains missing scores without drawing zeroes', async () => {
    await mount()
    host.querySelectorAll('.delta-card')[1].click()
    await settle()
    expect(host.querySelectorAll('.growth-chart [data-dimension]')).toHaveLength(1)
    expect(host.querySelector('[data-dimension="grammarScore"] polyline')).not.toBeNull()
    host.querySelectorAll('.delta-card')[0].click()
    await settle()
    expect(host.querySelectorAll('.growth-chart circle')).toHaveLength(0)
    expect(host.querySelector('.growth-chart').textContent).toContain('本期词汇暂无评分数据')
    host.querySelectorAll('.delta-card')[0].click()
    await settle()
    expect(host.querySelector('.growth-chart-head h3').textContent).toBe('六维能力变化趋势')
    expect(host.querySelector('[data-dimension="grammarScore"] polyline')).not.toBeNull()
  })

  it('aborts report loading when leaving and ignores a late response', async () => {
    let resolveReport
    api.getReport.mockImplementation(() => new Promise(resolve => { resolveReport = resolve }))
    await mount()
    const signal = api.getReport.mock.calls[0][1]
    app.unmount()
    app = null
    expect(signal.aborted).toBe(true)
    resolveReport(fixture())
    await settle()
    expect(host.querySelector('.narrative-report')).toBeNull()
    expect(api.getReport).toHaveBeenCalledTimes(1)
  })

  it('keeps the fact report after analysis fails and prevents duplicate generation', async () => {
    let rejectAnalysis
    api.analyzeReport.mockImplementation(() => new Promise((resolve, reject) => { rejectAnalysis = reject }))
    await mount()
    const button = host.querySelector('.analysis-button')
    button.click()
    button.click()
    await settle()
    expect(api.analyzeReport).toHaveBeenCalledTimes(1)
    expect(api.analyzeReport).toHaveBeenCalledWith('ALL', expect.any(AbortSignal))
    expect(host.querySelector('.narrative-summary').textContent).toContain('总体学习结论')
    rejectAnalysis(new Error('模型暂不可用'))
    await settle()
    expect(host.querySelector('.analysis-error').textContent).toContain('已保留当前报告')
    expect(host.querySelector('.narrative-summary').textContent).toContain('总体学习结论')
    expect(button.disabled).toBe(false)
  })

  it('generates analysis for all history while preserving the line chart', async () => {
    api.analyzeReport.mockResolvedValue({ ...fixture(), mode: 'AI', summary: 'AI 总体学习结论' })
    await mount()
    host.querySelector('.analysis-button').click()
    await settle()
    expect(api.analyzeReport).toHaveBeenCalledWith('ALL', expect.any(AbortSignal))
    expect(host.querySelector('.narrative-summary').textContent).toContain('AI 总体学习结论')
    expect(host.querySelector('.analysis-button').disabled).toBe(true)
    expect(host.querySelector('[data-dimension="grammarScore"] polyline')).not.toBeNull()
  })

  it('opens actual evidence, keeps zero scores, and renders feedback as text', async () => {
    await mount()
    host.querySelector('.evidence-link').click()
    await settle()
    expect(host.querySelector('#report-evidence').open).toBe(true)
    expect(host.querySelector('.narrative-evidence li').classList.contains('highlighted')).toBe(true)
    expect(host.querySelector('.narrative-evidence').textContent).toContain('答对 0/4 题')
    expect(host.querySelector('.evidence-feedback').textContent).toContain('<img')
    expect(host.querySelector('.narrative-evidence img')).toBeNull()
    expect(host.querySelector('.narrative-footer a').getAttribute('href')).toBe('/plan/overview')
    expect(api.analyzeReport).not.toHaveBeenCalled()
  })

  it('distinguishes failed loading from a truly empty report and supports retry', async () => {
    api.getReport.mockRejectedValueOnce(new Error('读取失败')).mockResolvedValue(fixture(0))
    await mount()
    expect(host.querySelector('[role="alert"]').textContent).toContain('读取失败')
    expect(host.querySelector('.narrative-report')).toBeNull()
    host.querySelector('.empty-state button').click()
    await settle()
    expect(host.querySelector('.narrative-meta').textContent).toContain('0 次练习')
    expect(host.querySelector('.analysis-button').disabled).toBe(true)
    expect(host.querySelector('.overview-cards').textContent).toContain('—')
  })
})
