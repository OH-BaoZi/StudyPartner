// @vitest-environment jsdom
import { createApp, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Diagnosis from '../Index.vue'

const mocks = vi.hoisted(() => ({ diagnoseByFile: vi.fn(), push: vi.fn() }))
vi.mock('@/api/modules/diagnosis', () => ({ diagnosisAPI: { diagnoseByFile: mocks.diagnoseByFile } }))
vi.mock('@/stores/modules/student', () => ({
  useStudentStore: () => ({ isLoggedIn: true, getUserId: 'synthetic' })
}))
vi.mock('@/composables/useAuth', () => ({ useAuth: () => ({ openLogin: vi.fn() }) }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: mocks.push }) }))
vi.mock('element-plus', () => ({ ElMessage: { success: vi.fn(), error: vi.fn() } }))

let app, host
const settle = async () => {
  for (let i = 0; i < 8; i++) await Promise.resolve()
  await nextTick()
}
const mountUpload = async () => {
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(Diagnosis)
  app.mount(host)
  host.querySelector('.choice-card').click()
  await nextTick()
}
const submit = async () => {
  host.querySelector('.form-actions .meeko-btn').click()
  await settle()
}
const resultItem = label => [...host.querySelectorAll('.result-card .profile-item')]
  .find(item => item.querySelector('.label')?.textContent === label)

beforeEach(() => {
  vi.clearAllMocks()
})
afterEach(() => {
  app?.unmount()
  host?.remove()
  vi.restoreAllMocks()
})

describe('uploaded material diagnosis', () => {
  it.each([
    { listeningScore: null, speakingScore: null },
    { listeningScore: 72, speakingScore: 0 }
  ])('shows training guidance instead of audio assessment for $listeningScore/$speakingScore', async scores => {
    mocks.diagnoseByFile.mockResolvedValue({
      examType: 'CET4', vocabularyScore: 70, grammarScore: 65, readingScore: null,
      writingScore: 68, ...scores
    })
    await mountUpload()
    expect(host.textContent).toContain('资料上传不评估听力和口语')
    const input = host.querySelector('input[type="file"]')
    Object.defineProperty(input, 'files', { value: [new File(['Written English practice'], 'practice.txt', { type: 'text/plain' })] })
    input.dispatchEvent(new Event('change', { bubbles: true }))
    await nextTick()

    await submit()

    expect(mocks.diagnoseByFile).toHaveBeenCalledTimes(1)
    expect(mocks.diagnoseByFile.mock.calls[0][0].get('file').name).toBe('practice.txt')
    expect(resultItem('听力得分').querySelector('.value').textContent.trim()).toBe('请通过训练提升分数')
    expect(resultItem('口语得分').querySelector('.value').textContent.trim()).toBe('请通过训练提升分数')
    expect(resultItem('语法得分').querySelector('.score').textContent).toBe('65')
    expect(resultItem('写作得分').querySelector('.score').textContent).toBe('68')
  })

  it('applies the same guidance to text-only material submissions', async () => {
    mocks.diagnoseByFile.mockResolvedValue({ grammarScore: 60 })
    await mountUpload()
    const description = host.querySelector('textarea')
    description.value = '这是我的翻译作业'
    description.dispatchEvent(new Event('input', { bubbles: true }))
    await nextTick()

    await submit()

    expect(mocks.diagnoseByFile.mock.calls[0][0].get('file')).toBeNull()
    expect(mocks.diagnoseByFile.mock.calls[0][0].get('description')).toBe('这是我的翻译作业')
    expect(resultItem('听力得分').textContent).toContain('请通过训练提升分数')
    expect(resultItem('口语得分').textContent).toContain('请通过训练提升分数')
  })

  it('keeps the input after diagnosis fails without displaying a successful profile', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    mocks.diagnoseByFile.mockRejectedValue(new Error('材料不足以评估能力'))
    await mountUpload()
    const description = host.querySelector('textarea')
    description.value = '材料不足'
    description.dispatchEvent(new Event('input', { bubbles: true }))
    await nextTick()

    await submit()

    expect(host.querySelector('.result-card')).toBeNull()
    expect(host.querySelector('textarea').value).toBe('材料不足')
    expect(host.querySelector('.form-actions .meeko-btn').textContent).toContain('开始诊断')
  })
})
