// @vitest-environment jsdom
import { createApp, h, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import WrongQuestions from '../WrongQuestions.vue'

const api = vi.hoisted(() => ({ list: vi.fn(), unresolvedCount: vi.fn(), similar: vi.fn(), resolve: vi.fn() }))
vi.mock('@/api/modules/wrongQuestions', () => ({ wrongQuestionsAPI: api }))
vi.mock('@/stores/modules/student', () => ({ useStudentStore: () => ({ isLoggedIn: true, getUserId: 'synthetic' }) }))

let app, host, play, pause
const settle = async () => {
  for (let i = 0; i < 8; i++) await Promise.resolve()
  await nextTick()
}
const listening = (extra = {}) => ({
  id: 7, practiceType: 'LISTENING', materialId: 31, materialTitle: '听力材料',
  stem: 'What does the man mean?', audioUrl: '/audio/synthetic.mp3',
  listeningTranscript: null, status: 'UNRESOLVED', wrongCount: 1, ...extra
})
const mount = async rows => {
  api.list.mockResolvedValue(rows)
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp(WrongQuestions)
  app.component('RouterLink', {
    props: { to: { type: String, default: '' } },
    render() { return h('a', { href: this.to }, this.$slots.default?.()) }
  })
  app.mount(host)
  await settle()
}

beforeEach(() => {
  vi.clearAllMocks()
  sessionStorage.clear()
  api.unresolvedCount.mockResolvedValue({ count: 1 })
  play = vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue()
  pause = vi.spyOn(HTMLMediaElement.prototype, 'pause').mockImplementation(() => {})
})
afterEach(() => {
  app?.unmount()
  host?.remove()
  vi.restoreAllMocks()
  sessionStorage.clear()
})

describe('听力错题回顾', () => {
  it('缺原文时从头重播原音频，不生成题目或标记解决', async () => {
    await mount([listening()])
    const card = host.querySelector('.wq-card')
    expect(card.textContent).toContain('暂无听力原文')
    expect(card.textContent).not.toContain('同类题重练')
    const audio = card.querySelector('audio')
    expect(audio.getAttribute('src')).toBe('/audio/synthetic.mp3')
    audio.currentTime = 45
    card.querySelector('.listening-review button').click()
    await settle()
    expect(audio.currentTime).toBe(0)
    expect(play).toHaveBeenCalledTimes(1)
    expect(api.similar).not.toHaveBeenCalled()
    expect(api.resolve).not.toHaveBeenCalled()
    expect(card.querySelector('.wq-status').textContent).toBe('未解决')
  })

  it('保留有原文的听力和其他错题操作，原文按纯文本显示', async () => {
    await mount([listening({ listeningTranscript: '<img src=x onerror=alert(1)> A conversation.' }), {
      id: 8, stem: 'Choose the correct tense.', status: 'UNRESOLVED', wrongCount: 1
    }])
    const cards = host.querySelectorAll('.wq-card')
    expect(cards[0].textContent).not.toContain('暂无听力原文')
    expect(cards[0].querySelector('.transcript').textContent).toContain('<img src=x onerror=alert(1)>')
    expect(cards[0].querySelector('img')).toBeNull()
    expect(cards[0].textContent).toContain('同类题重练')
    expect(cards[1].querySelector('.listening-review')).toBeNull()
    expect(cards[1].textContent).toContain('同类题重练')
  })

  it('缺音频时禁用重播并提供训练入口', async () => {
    await mount([listening({ audioUrl: null })])
    expect(host.querySelector('.listening-review button').disabled).toBe(true)
    expect(host.querySelector('audio')).toBeNull()
    expect(host.textContent).toContain('原听力音频未关联或已不可用')
    expect(host.querySelector('.listening-review a').getAttribute('href')).toBe('/learning/listening')
  })

  it('播放失败时显示可重试错误，不显示成功状态', async () => {
    play.mockRejectedValueOnce(new Error('offline'))
    await mount([listening()])
    host.querySelector('.listening-review button').click()
    await settle()
    expect(host.querySelector('[role="alert"]').textContent).toContain('暂时无法播放')
    const audio = host.querySelector('audio')
    audio.dispatchEvent(new Event('error'))
    await settle()
    expect(host.querySelector('[role="alert"]').textContent).toContain('音频加载失败')
    host.querySelector('.listening-review button').click()
    await settle()
    expect(host.querySelector('[role="alert"]')).toBeNull()
  })

  it('切换错题或离开页面时暂停上一段录音', async () => {
    await mount([listening(), listening({ id: 8, audioUrl: '/audio/second.mp3' })])
    const audios = host.querySelectorAll('audio')
    Object.defineProperty(audios[0], 'paused', { value: false, configurable: true })
    Object.defineProperty(audios[1], 'paused', { value: false, configurable: true })
    audios[0].dispatchEvent(new Event('play'))
    await settle()
    pause.mockClear()
    audios[1].dispatchEvent(new Event('play'))
    await settle()
    expect(pause.mock.instances).toContain(audios[0])
    pause.mockClear()
    app.unmount()
    app = null
    expect(pause.mock.instances).toContain(audios[1])
  })
})
