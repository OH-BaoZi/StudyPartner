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
    // 优先挑中文语音；voices 列表可能异步加载，拿不到就用浏览器默认
    const voice = (window as any).speechSynthesis
      .getVoices()
      .find((v: SpeechSynthesisVoice) => v.lang && v.lang.toLowerCase().startsWith('zh'))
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
  let recognition: any = null

  const stopListening = () => {
    if (recognition) {
      try {
        recognition.stop()
      } catch {
        // 已停止，无需处理
      }
      recognition = null
    }
    listening.value = false
  }

  /**
   * 开始语音输入；识别到最终结果时回调 onResult（追加语义由调用方决定），
   * 出错走 onError（权限拒绝/网络失败等），结束自动回到空闲态。
   */
  const startListening = (onResult: (text: string) => void, onError?: (message: string) => void) => {
    if (!SpeechRecognitionCtor) return
    stopListening()
    recognition = new SpeechRecognitionCtor()
    recognition.lang = lang
    recognition.interimResults = false
    recognition.continuous = false
    recognition.onresult = (event: any) => {
      let finalText = ''
      for (let i = 0; i < event.results.length; i++) {
        const result = event.results[i]
        const alternative = result?.[0]
        if (!alternative?.transcript) continue
        if (result.isFinal) finalText += alternative.transcript
      }
      if (finalText.trim()) onResult(finalText.trim())
    }
    recognition.onerror = (event: any) => {
      onError?.(
        event.error === 'not-allowed' || event.error === 'service-not-allowed'
          ? '麦克风权限被拒绝，请在浏览器地址栏允许使用麦克风'
          : '语音识别暂时不可用，请稍后再试'
      )
    }
    recognition.onend = () => {
      listening.value = false
    }
    try {
      recognition.start()
      listening.value = true
    } catch {
      listening.value = false
    }
  }

  onBeforeUnmount(() => {
    stopSpeaking()
    stopListening()
  })

  return {
    ttsSupported,
    sttSupported,
    speakingKey,
    listening,
    toggleSpeak,
    stopSpeaking,
    startListening,
    stopListening
  }
}
