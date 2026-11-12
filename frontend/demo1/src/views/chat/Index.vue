<template>
  <div class="chat-page">
    <div class="chat-container" :class="{ 'history-collapsed': !showSidebar }">
      <!-- 左侧会话列表 -->
      <ChatHistory ref="historyPanel" :sessions="sessions" :current-session-id="currentSessionId" :show-sidebar="showSidebar"
        @new-session="newSession" @select="loadSession" @close="closeSidebar" />
      <div v-if="isMobile && showSidebar" class="history-backdrop" aria-hidden="true" @click="closeSidebar"></div>

      <!-- 右侧聊天区域 -->
      <div class="chat-main" :inert="isMobile && showSidebar">
        <div class="chat-card">
          <!-- 顶部 - 黑色粗体标题 -->
          <div class="chat-header">
            <div class="header-left">
              <span class="meeko-eyebrow">AI CHAT</span>
              <h2>AI 学伴对话</h2>
              <p>和 AI 学伴自由对话,问问题、练口语、查知识点</p>
            </div>
            <button
              ref="historyToggle"
              class="toggle-sidebar"
              type="button"
              :aria-label="showSidebar ? '收起会话历史' : '展开会话历史'"
              :title="showSidebar ? '收起会话历史' : '展开会话历史'"
              :aria-expanded="showSidebar"
              aria-controls="chat-history"
              @click="toggleSidebar"
            >
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" aria-hidden="true">
                <rect x="3" y="4" width="18" height="16" rx="2" />
                <path d="M9 4v16" />
              </svg>
              <span>{{ showSidebar ? '收起历史' : '会话历史' }}</span>
            </button>
          </div>

          <!-- 消息区（支持拖拽上传） -->
          <div
            class="chat-messages"
            ref="messageContainer"
            @dragover.prevent="onDragOver"
            @dragleave.prevent="onDragLeave"
            @drop.prevent="onDrop"
          >
            <div v-if="isDragging" class="drag-overlay">
              <p>松开鼠标即可上传文件</p>
            </div>

            <ChatMessageList :messages="messages" :tts-supported="ttsSupported" :speaking-key="speakingKey ?? undefined"
              @speak="message => toggleSpeak(message.id, message.content)" @retry="retryMessage" />
          </div>

          <ChatComposer v-model="userInput" :files="selectedFiles" :loading="loading" :streaming="isStreaming"
            :stt-supported="sttSupported" :listening="listening" @send="handleSend" @stop="stopGeneration"
            @listen="toggleListening" @remove-file="removeFile" @files="addFiles" />

          <!-- 未登录提示 -->
          <div v-if="!userStore.isLoggedIn" class="login-mask">
            <div class="login-mask-content">
              <p>登录后即可开始对话</p>
              <a class="meeko-btn" @click="openLogin">登录 / 注册 →</a>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
// @ts-check
import { ref, nextTick, onMounted, onBeforeUnmount, watch } from 'vue'
import { useStudentStore } from '@/stores/modules/student'
import { useChatStore } from '@/stores/modules/chat'
import { storeToRefs } from 'pinia'
import { useAuth } from '@/composables/useAuth'
import { useChatStream } from '@/composables/useChatStream'
import { useSpeech } from '@/composables/useSpeech'
import ChatHistory from '@/components/chat/ChatHistory.vue'
import ChatMessageList from '@/components/chat/ChatMessageList.vue'
import ChatComposer from '@/components/chat/ChatComposer.vue'
import { ElMessage } from 'element-plus'

const userStore = useStudentStore()
const chatStore = useChatStore()
const { openLogin } = useAuth()

// 流式编排：状态机 + 分级重试 + 停止 + 生命周期清理
const { streaming: isStreaming, run: runStream, stop: stopStream } = useChatStream()

// 语音多模态：TTS 朗读回答 + 语音输入（浏览器 Web Speech，不支持的浏览器入口自动隐藏）
const {
  ttsSupported,
  sttSupported,
  speakingKey,
  listening,
  toggleSpeak,
  stopSpeaking,
  startListening,
  stopListening
} = useSpeech()

const sidebarMedia = window.matchMedia('(max-width: 767px)')
const isMobile = ref(sidebarMedia.matches)
const showSidebar = ref(!isMobile.value)
const historyPanel = ref(/** @type {InstanceType<typeof ChatHistory> | null} */ (null))
const historyToggle = ref(/** @type {HTMLButtonElement | null} */ (null))

const closeSidebar = async () => {
  showSidebar.value = false
  await nextTick()
  historyToggle.value?.focus()
}

const toggleSidebar = async () => {
  if (showSidebar.value) {
    await closeSidebar()
    return
  }
  showSidebar.value = true
  await nextTick()
  historyPanel.value?.focus()
}

const onSidebarViewportChange = (event) => {
  const historyHasFocus = document.activeElement?.closest('#chat-history')
  isMobile.value = event.matches
  showSidebar.value = !event.matches
  if (event.matches && historyHasFocus) {
    nextTick(() => historyToggle.value?.focus())
  }
}

const userInput = ref('')
const isDragging = ref(false)
const selectedFiles = ref(/** @type {File[]} */ ([]))
const messageContainer = ref(/** @type {HTMLDivElement | null} */ (null))

// 使用 storeToRefs 正确提取响应式引用
const { sessions, messages, loading, currentSessionId } = storeToRefs(chatStore)

onMounted(async () => {
  sidebarMedia.addEventListener('change', onSidebarViewportChange)
  if (!userStore.isLoggedIn) return
  await chatStore.loadSessions(userStore.getUserId)
  if (sessions.value.length) {
    await chatStore.loadHistory(sessions.value[0].sessionId)
    scrollToBottom()
  } else {
    chatStore.newSession()
  }
})

// 切换会话/新会话前先停止进行中的流式，避免旧流继续写消息与后台空耗
const loadSession = async (sid) => {
  if (isMobile.value) closeSidebar()
  if (isStreaming.value) stopStream()
  if (sid === currentSessionId.value) return
  await chatStore.loadHistory(sid)
  scrollToBottom()
}

const newSession = () => {
  if (isMobile.value) closeSidebar()
  if (isStreaming.value) stopStream()
  chatStore.newSession()
  scrollToBottom()
}

// 离开页面时停止流式并释放连接
onBeforeUnmount(() => {
  sidebarMedia.removeEventListener('change', onSidebarViewportChange)
  if (isStreaming.value) stopStream()
})

// 监听 sessions 变化，触发侧边栏更新
watch(
  sessions,
  () => {
    nextTick(() => {})
  },
  { deep: true }
)

// 监听当前会话ID变化，确保active状态正确
watch(currentSessionId, () => {
  nextTick(() => {})
})

const scrollToBottom = () => {
  nextTick(() => {
    if (messageContainer.value) {
      messageContainer.value.scrollTop = messageContainer.value.scrollHeight
    }
  })
}

// 文件选择与拖拽共用校验
const addFiles = (files) => {
  const validTypes = ['.pdf', '.doc', '.docx', '.txt', '.jpg', '.png', '.xlsx', '.xls']
  files.forEach((file) => {
    const ext = '.' + file.name.split('.').pop().toLowerCase()
    if (validTypes.includes(ext)) {
      selectedFiles.value.push(file)
    } else {
      ElMessage.warning(`不支持的文件类型: ${file.name}`)
    }
  })
}

const removeFile = (idx) => {
  selectedFiles.value.splice(idx, 1)
}

// ===== 拖拽上传 =====
const onDragOver = () => {
  isDragging.value = true
}

const onDragLeave = (e) => {
  if (e.target === messageContainer.value) {
    isDragging.value = false
  }
}

const onDrop = (e) => {
  isDragging.value = false
  const files = Array.from(e.dataTransfer.files || [])
  if (files.length) addFiles(files)
}

// ===== 发送消息 =====
const handleSend = async () => {
  if (!userStore.isLoggedIn) {
    openLogin()
    return
  }
  // 流式进行中禁止并发发送（输入框已禁用，这里兜底）
  if (isStreaming.value) return

  // 发送新问题前收掉上一条回答的朗读，避免声音与新一轮回答交叠
  stopSpeaking()

  const content = userInput.value.trim()
  const files = [...selectedFiles.value]
  if (!content && !files.length) return

  const userMsg = {
    role: /** @type {const} */ ('user'),
    content: content || '(上传了文件)',
    files: files.length ? files.map((f) => ({ name: f.name, size: f.size })) : undefined
  }
  chatStore.addMessage(userMsg)
  userInput.value = ''
  selectedFiles.value = []
  scrollToBottom()

  // 文件上传保持非流式通道
  if (files.length) {
    try {
      const response = await chatStore.sendMessage({
        studentId: userStore.getUserId,
        content,
        files
      })
      chatStore.addMessage({
        role: 'assistant',
        state: 'done',
        content: response?.content || '收到您的信息,请稍等...',
        agentTrace: response?.agentTrace || [],
        citations: response?.citations || [],
        memoryInjected: response?.memoryInjected || false,
        contextSummary: response?.contextSummary || '',
        agentUsed: response?.agentUsed || false
      })
    } catch (error) {
      chatStore.addMessage({
        role: 'assistant',
        state: 'error',
        content: '',
        errorInfo: { message: (/** @type {import('@/types/learning').ApiError} */ (error))?.message || '文件发送失败，请稍后再试。' }
      })
    } finally {
      scrollToBottom()
      await chatStore.loadSessions(userStore.getUserId)
    }
    return
  }

  // 纯文本：流式通道。占位消息的状态字段驱动 UI：
  // pending（等首包）→ streaming（token 中）→ done / error / stopped
  const assistant = chatStore.addMessage({
    role: 'assistant',
    content: '',
    state: 'pending',
    phase: '正在分析你的问题…',
    agentTrace: [],
    agentUsed: true,
    requestId: crypto.randomUUID(),
    retryContent: content
  })
  scrollToBottom()
  await runAssistantTurn(content, assistant)
}

/**
 * 运行一轮流式回答。占位消息的状态流转全部经由 update patch 写回，
 * 错误分级与重试由 useChatStream 负责，这里只消费回调更新 UI。
 */
const runAssistantTurn = async (content, assistant) => {
  const update = (patch) => chatStore.updateMessage(assistant.id, patch)
  let accumulated = ''
  try {
    await runStream({
      payload: {
        requestId: assistant.requestId,
        studentId: userStore.getUserId,
        sessionId: currentSessionId.value,
        content
      },
      handlers: {
        onPhase: (phase) => {
          update({ phase })
          scrollToBottom()
        },
        onToken: (token) => {
          accumulated += token
          update({ content: accumulated, state: 'streaming', phase: '' })
          scrollToBottom()
        },
        onState: (state) => {
          if (state?.type === 'retrying') {
            // 重试后从零重新累积，避免旧半截与新全文拼接
            accumulated = ''
            update({ content: '', phase: `回答中断，正在自动重连（第 ${(state.attempt ?? 0) + 1} 次）…` })
          } else if (state?.type === 'fallback') {
            // 降级答案以服务端完整回答为准；已有半截保留展示，不再累积
            accumulated = ''
            update({ phase: '正在切换备用回答通道…' })
          }
          scrollToBottom()
        },
        onDone: (response) => {
          currentSessionId.value = response?.sessionId || currentSessionId.value
          const answer = response?.content || ''
          update({
            content: answer || accumulated,
            state: 'done',
            phase: '',
            agentTrace: response?.agentTrace || [],
            citations: response?.citations || [],
            memoryInjected: response?.memoryInjected || false,
            contextSummary: response?.contextSummary || '',
            timings: response?.timings,
            replayed: response?.replayed,
            masteryDelta: response?.masteryDelta || []
          })
        }
      }
    })
  } catch (error) {
    const failure = /** @type {import('@/types/learning').ApiError} */ (error)
    if (failure?.code === 'ABORTED') {
      // 用户停止：保留已生成内容
      update({ state: 'stopped', phase: '' })
    } else {
      update({
        state: 'error',
        phase: '',
        errorInfo: { code: failure?.code, message: failure?.message }
      })
    }
  } finally {
    scrollToBottom()
    await chatStore.loadSessions(userStore.getUserId)
  }
}

// 错误气泡上的重试：替换失败占位消息，用原内容重发
const retryMessage = async (msg) => {
  if (isStreaming.value || !msg.retryContent) return
  chatStore.removeMessage(msg.id)
  const assistant = chatStore.addMessage({
    role: 'assistant',
    content: '',
    state: 'pending',
    phase: '正在分析你的问题…',
    agentTrace: [],
    agentUsed: true,
    requestId: msg.requestId,
    retryContent: msg.retryContent
  })
  scrollToBottom()
  await runAssistantTurn(msg.retryContent, assistant)
}

// 停止当前生成（后端会同步取消 LLM 订阅并保存已生成的部分）
const stopGeneration = () => {
  stopStream()
}

// 语音输入开关：识别完成的文字追加进输入框（留出空格便于续写）
const toggleListening = () => {
  if (listening.value) {
    stopListening()
    return
  }
  startListening(
    (text) => {
      userInput.value = userInput.value ? userInput.value + ' ' + text : text
    },
    (message) => {
      ElMessage.warning(message)
    }
  )
}
</script>

<style lang="scss" src="@/components/chat/chat.scss"></style>
