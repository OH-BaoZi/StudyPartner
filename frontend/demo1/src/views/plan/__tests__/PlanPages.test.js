// @vitest-environment jsdom
import { createApp, nextTick, reactive } from 'vue'
import ElementPlus, { ElMessage } from 'element-plus'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Detail from '../Detail.vue'
import Adjust from '../Adjust.vue'

const mocks = vi.hoisted(() => ({ detail: vi.fn(), ai: vi.fn(), manual: vi.fn(), push: vi.fn() }))
let route
vi.mock('vue-router', () => ({ useRoute: () => route, useRouter: () => ({ push: mocks.push }) }))
vi.mock('@/api/modules/plan', () => ({ planAPI: { getPlansDetail: mocks.detail, adjustPlanByAI: mocks.ai, adjustPlan: mocks.manual } }))
let app, host
async function settle() { for (let i = 0; i < 12; i++) await Promise.resolve(); await nextTick() }
async function mount(component) {
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(component)
  app.use(ElementPlus)
  app.config.globalProperties.$router = { push: mocks.push, back: vi.fn() }
  app.mount(host)
  await settle()
}
beforeEach(() => { vi.clearAllMocks(); route = reactive({ params: { id: '7' } }) })
afterEach(() => { app?.unmount(); host?.remove(); ElMessage.closeAll() })

describe('plan detail and adjustment', () => {
  it('leaves skeleton state after a missing plan and supports retry', async () => {
    mocks.detail.mockRejectedValueOnce({ response: { status: 404 } }).mockResolvedValueOnce({ planName: '已恢复', planJson: '{}', progress: 0 })
    await mount(Detail)
    expect(host.querySelector('.el-skeleton')).toBeNull()
    expect(host.textContent).toContain('学习计划不存在或无法访问')
    ;[...host.querySelectorAll('button')].find(b => b.textContent.includes('重新加载')).click()
    await settle()
    expect(host.textContent).toContain('已恢复')
  })

  it('shows legacy JSON goal and milestones when older entity fields are empty', async () => {
    mocks.detail.mockResolvedValue({ planName: '旧计划', planJson: JSON.stringify({ longTermGoal: '巩固英语基础', milestones: [{ week: 1, focus: '语法', target: '完成重练' }] }) })
    await mount(Detail)
    expect(host.textContent).toContain('巩固英语基础')
    expect(host.textContent).toContain('完成重练')
  })

  it('uses the AI endpoint and does not report success or navigate on failure', async () => {
    mocks.ai.mockRejectedValueOnce(new Error('调整失败')).mockResolvedValueOnce({ weeklyPlans: [] })
    await mount(Adjust)
    const reason = host.querySelector('textarea')
    reason.value = '每天最多15分钟'
    reason.dispatchEvent(new Event('input', { bubbles: true }))
    await nextTick()
    const submit = [...host.querySelectorAll('button')].find(b => b.textContent.includes('提交调整'))
    submit.click()
    await settle()
    expect(mocks.ai).toHaveBeenCalledWith('7', expect.objectContaining({ reason: '每天最多15分钟' }))
    expect(mocks.manual).not.toHaveBeenCalled()
    expect(mocks.push).not.toHaveBeenCalled()
    submit.click()
    await settle()
    expect(mocks.push).toHaveBeenCalledWith('/plan/detail/7')
  })
})
