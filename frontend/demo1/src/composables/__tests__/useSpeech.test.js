// @vitest-environment jsdom
import { createApp } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSpeech } from '../useSpeech'

let app, host, api, instances, synthesis
class Recognition {
  constructor() { instances.push(this) }
  start = vi.fn()
  stop = vi.fn()
  abort = vi.fn()
}
const mount = (options = {}) => {
  host = document.createElement('div')
  app = createApp({ setup() { api = useSpeech({ lang: 'en-US', ...options }); return () => null } })
  app.mount(host)
}
beforeEach(() => {
  vi.useFakeTimers()
  instances = []
  window.SpeechRecognition = Recognition
  synthesis = { cancel: vi.fn(), speak: vi.fn(), getVoices: vi.fn(() => [{ lang: 'zh-CN' }]) }
  Object.defineProperty(window, 'speechSynthesis', { configurable: true, value: synthesis })
  vi.stubGlobal('SpeechSynthesisUtterance', class { constructor(text) { this.text = text } })
  mount()
})
afterEach(() => {
  app.unmount()
  vi.useRealTimers()
  vi.unstubAllGlobals()
  delete window.SpeechRecognition
})

describe('Web Speech states', () => {
  it.each(['network', 'not-allowed', 'no-speech', 'audio-capture'])('offers speech retry instead of text editing for voice-only %s failures', error => {
    app.unmount()
    mount({ allowTextFallback: false })
    api.startListening(vi.fn())
    instances[0].onerror({ error })
    instances[0].onend()
    expect(api.speechError.value).toContain('重新录音')
    expect(api.speechError.value).not.toContain('输入或修改文字')
    expect(api.listening.value).toBe(false)
    expect(vi.getTimerCount()).toBe(0)
  })
  it.each(['network', 'not-allowed', 'no-speech', 'audio-capture'])('makes %s visible without automatic restart', error => {
    const result = vi.fn()
    api.startListening(result)
    instances[0].onerror({ error })
    instances[0].onend()
    expect(api.listening.value).toBe(false)
    expect(api.speechError.value).toContain('输入或修改文字')
    expect(instances).toHaveLength(1)
    expect(result).not.toHaveBeenCalled()
    expect(vi.getTimerCount()).toBe(0)
  })
  it('cleans up no-result and timeout sessions and permits explicit retry', () => {
    api.startListening(vi.fn())
    instances[0].onend()
    expect(api.speechError.value).toContain('没有返回文字')
    api.startListening(vi.fn())
    vi.advanceTimersByTime(60000)
    expect(api.speechError.value).toContain('超时')
    expect(instances[1].stop).toHaveBeenCalledOnce()
    expect(instances).toHaveLength(2)
    expect(vi.getTimerCount()).toBe(0)
  })
  it('accepts only final results and aborts pending work on unmount', () => {
    const result = vi.fn()
    api.startListening(result)
    const final = [{ transcript: 'My campus library is quiet.' }]
    final.isFinal = true
    instances[0].onresult({ resultIndex: 0, results: [final] })
    expect(result).toHaveBeenCalledWith('My campus library is quiet.')
    app.unmount()
    expect(instances[0].abort).toHaveBeenCalledOnce()
    expect(vi.getTimerCount()).toBe(0)
  })
  it('selects an English voice or clearly reports its absence', () => {
    api.toggleSpeak('a', 'Hello')
    expect(api.voiceWarning.value).toContain('未提供英语音色')
    const english = { lang: 'en-GB' }
    synthesis.getVoices.mockReturnValue([english])
    api.toggleSpeak('b', 'Hello')
    expect(synthesis.speak.mock.calls.at(-1)[0].voice).toBe(english)
    expect(api.voiceWarning.value).toBe('')
  })
})
