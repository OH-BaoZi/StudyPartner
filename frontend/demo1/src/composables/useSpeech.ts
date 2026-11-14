import { ref, onBeforeUnmount } from 'vue'

/**
 * 浏览器端语音能力封装（Web Speech API，零后端成本）：
 * - TTS 朗读：助手回答一键朗读/停止（speechSynthesis）
 * - 语音输入：麦克风说话转文字（SpeechRecognition，Chromium 系支持）
 * 两者均做能力检测，不支持的浏览器入口自动隐藏，不影响原有交互。
 */

interface SpeechOptions {
  lang?: string
  rate?: number
  allowTextFallback?: boolean
}

/** 把 markdown/引用标记剥离成适合朗读的纯文本 */
function stripForSpeech(text: string): string {
  return text
    .replace(/```[\s\S]*?```/g, '，代码略。')
    .replace(/\[(\d+)\]/g, '')
    .replace(/[#*_>|`~-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}

export function useSpeech(options: SpeechOptions = {}) {
  const lang = options.lang ?? 'zh-CN'
  const rate = options.rate ?? 1

  // ---- TTS 朗读 ----
  const ttsSupported = typeof window !== 'undefined' && 'speechSynthesis' in window
  /** 正在朗读的消息标识（消息 id），用于按钮状态切换 */
  const speakingKey = ref<string | number | null>(null)
  const voiceWarning = ref('')

  const stopSpeaking = () => {
    if (!ttsSupported) return
    ;(window as any).speechSynthesis.cancel()
    speakingKey.value = null
  }

  const speak = (key: string | number, text: string) => {
    if (!ttsSupported || !text) return
    stopSpeaking()
    const utterance = new SpeechSynthesisUtterance(stripForSpeech(text))
    utterance.lang = lang
    utterance.rate = rate
    const language = lang.toLowerCase().split('-')[0]
    const voice = (window as any).speechSynthesis
      .getVoices()
      .find((v: SpeechSynthesisVoice) => v.lang?.toLowerCase().startsWith(language))
    voiceWarning.value = voice ? '' : `系统未提供${language === 'en' ? '英语' : lang}音色，朗读效果取决于浏览器语音设置`
    if (voice) utterance.voice = voice
    utterance.onend = () => {
      speakingKey.value = null
    }
    utterance.onerror = () => {
      speakingKey.value = null
    }
    speakingKey.value = key
    ;(window as any).speechSynthesis.speak(utterance)
  }

  const toggleSpeak = (key: string | number, text: string) => {
    if (speakingKey.value === key) {
      stopSpeaking()
    } else {
      speak(key, text)
    }
  }

  // ---- 语音输入 ----
  const w = typeof window !== 'undefined' ? (window as any) : ({} as any)
  const SpeechRecognitionCtor = w.SpeechRecognition || w.webkitSpeechRecognition
  const sttSupported = !!SpeechRecognitionCtor
  const listening = ref(false)
  const speechError = ref('')
  let recognition: any = null
  let timeout: ReturnType<typeof setTimeout> | null = null
  const clearTimer = () => {
    if (timeout) clearTimeout(timeout)
    timeout = null
  }

  const stopListening = () => {
    clearTimer()
    if (recognition) {
      try {
        recognition.stop()
      } catch {
        // 已停止，无需处理
      }
    }
    listening.value = false
  }

  /**
   * 开始语音输入；识别到最终结果时回调 onResult（追加语义由调用方决定），
   * 出错走 onError（权限拒绝/网络失败等），结束自动回到空闲态。
   */
  const startListening = (onResult: (text: string) => void, onError?: (message: string) => void) => {
    const previous = recognition
    recognition = null
    previous?.abort()
    clearTimer()
    speechError.value = ''
    const fail = (message: string) => {
      if (speechError.value) return
      speechError.value = message + (options.allowTextFallback === false
        ? '，请检查语音服务后重新录音'
        : '，可在下方输入或修改文字后继续')
      onError?.(speechError.value)
    }
    if (!SpeechRecognitionCtor) {
      fail('此浏览器不支持语音转写')
      return
    }
    const current = new SpeechRecognitionCtor()
    recognition = current
    current.lang = lang
    current.interimResults = false
    current.continuous = false
    let received = false
    current.onresult = (event: any) => {
      if (recognition !== current) return
      let finalText = ''
      for (let i = event.resultIndex || 0; i < event.results.length; i++) {
        const result = event.results[i]
        const alternative = result?.[0]
        if (!alternative?.transcript) continue
        if (result.isFinal) finalText += alternative.transcript
      }
      if (finalText.trim()) {
        received = true
        onResult(finalText.trim())
      }
    }
    current.onerror = (event: any) => {
      if (recognition !== current) return
      const messages: Record<string, string> = {
        'not-allowed': '麦克风权限被拒绝，请在地址栏允许麦克风',
        'service-not-allowed': '浏览器语音服务不可用',
        network: '语音服务连接失败',
        'no-speech': '未识别到语音',
        'audio-capture': '未找到可用麦克风',
        aborted: '语音转写已停止'
      }
      fail(messages[event.error] || '语音转写失败')
      clearTimer()
      listening.value = false
    }
    current.onend = () => {
      if (recognition !== current) return
      clearTimer()
      listening.value = false
      recognition = null
      if (!received) fail('本次转写没有返回文字')
    }
    try {
      current.start()
      listening.value = true
      timeout = setTimeout(() => {
        if (recognition !== current) return
        if (!received) fail('语音转写等待超时')
        clearTimer()
        try { current.stop() } catch { /* 浏览器可能已结束会话 */ }
        listening.value = false
      }, 60000)
    } catch {
      listening.value = false
      recognition = null
      fail('无法启动语音转写')
    }
  }

  onBeforeUnmount(() => {
    stopSpeaking()
    clearTimer()
    const current = recognition
    recognition = null
    current?.abort()
  })

  return {
    ttsSupported,
    sttSupported,
    speakingKey,
    listening,
    speechError,
    voiceWarning,
    toggleSpeak,
    stopSpeaking,
    startListening,
    stopListening
  }
}
