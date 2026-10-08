<template>
  <div class="chat-page">
    <div class="chat-container">
      <!-- 左侧会话列表 -->
      <div class="chat-sidebar" :class="{ 'sidebar-open': showSidebar }">
        <div class="sidebar-header">
          <h3>会话历史</h3>
          <a class="new-session-btn" @click="newSession">+ 新会话</a>
        </div>
        <div class="session-list">
          <div
            v-for="s in sessions"
            :key="s.sessionId"
            class="session-item"
            :class="{ active: s.sessionId === currentSessionId }"
            @click="loadSession(s.sessionId)"
          >
            <span class="session-title">{{ s.title }}</span>
            <span class="session-time">{{ formatTime(s.updateTime) }}</span>
          </div>
        </div>
      </div>

      <!-- 右侧聊天区域 -->
      <div class="chat-main">
        <div class="chat-card">
          <!-- 顶部 - 黑色粗体标题 -->
          <div class="chat-header">
            <div class="header-left">
              <span class="meeko-eyebrow">AI CHAT</span>
              <h2>AI 学伴对话</h2>
              <p>和 AI 学伴自由对话,问问题、练口语、查知识点</p>
            </div>
            <button class="toggle-sidebar" @click="showSidebar = !showSidebar">
              <svg width="20" height="20" viewBox="0 0 20 20" fill="currentColor">
                <path d="M1 3h18v2H1V3zm0 6h18v2H1V9zm0 6h18v2H1v-2z" />
              </svg>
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

            <div v-for="msg in messages" :key="msg.id" class="message" :class="msg.role">
              <div class="msg-role">{{ msg.role === 'user' ? '我' : 'AI' }}</div>
              <div class="msg-content">
                <!-- Agent 决策过程：展示 AI 为回答这个问题调用了哪些能力 -->
                <div v-if="msg.agentTrace && msg.agentTrace.length" class="agent-trace">
                  <div class="agent-trace-title">
                    <span class="agent-dot"></span>
                    AI 的思考步骤
                  </div>
                  <div
                    v-for="(step, si) in msg.agentTrace"
                    :key="si"
                    class="agent-step"
                    :class="{ failed: step.success === false }"
                  >
                    <span class="step-index">{{ si + 1 }}</span>
                    <span class="step-label">{{ step.label || step.tool }}</span>
                    <span class="step-cost">{{ step.costMs }}ms</span>
                    <div v-if="step.detail" class="step-detail">
                      {{ stepDetailText(step.detail) }}
                    </div>
                  </div>
                </div>

                <!-- 记忆注入提示：展示本次实际结合的学情（与后端注入内容同源） -->
                <div v-if="msg.memoryInjected" class="memory-hint">
                  {{ msg.contextSummary || '已结合你的学情画像作答' }}
                </div>

                <div v-if="msg.phase" class="agent-live-hint">
                  <span class="agent-live-dot"></span>
                  <span>{{ msg.phase }}</span>
                </div>
                <div
                  v-if="msg.agentUsed && msg.agentTrace && msg.agentTrace.length"
                  class="agent-mini-hint"
                >
                  <span>✦</span>
                  <span>本次回答已调用 {{ msg.agentTrace.length }} 项学习能力</span>
                </div>
                <div class="msg-bubble" :class="{ streaming: msg.state === 'streaming' }">
                  <!-- 用户消息保持纯文本渲染，避免把输入当 HTML 执行 -->
                  <template v-if="msg.role === 'user'">{{ msg.content }}</template>
                  <div v-else class="markdown-body" v-html="renderAssistantContent(msg)"></div>
                </div>

                <!-- 语音朗读：生成结束后可一键收听（Web Speech，浏览器本能力，无需后端） -->
                <div
                  v-if="msg.role === 'assistant' && ttsSupported && !['pending', 'streaming'].includes(msg.state)"
                  class="msg-actions"
                >
                  <a class="voice-btn" @click="toggleSpeak(msg.id, msg.content)">
                    {{ speakingKey === msg.id ? '⏹ 停止朗读' : '🔊 朗读回答' }}
                  </a>
                </div>

                <!-- 生成被用户主动停止：保留部分内容 -->
                <div v-if="msg.state === 'stopped'" class="msg-stopped">
                  已停止生成，可继续提问或重新发送
                </div>

                <!-- 失败终态：分级错误文案 + 手动重试 -->
                <div v-if="msg.state === 'error'" class="msg-error">
                  <span class="error-text">{{
                    msg.errorInfo?.message || '抱歉，我遇到了一些问题，请稍后再试。'
                  }}</span>
                  <a v-if="msg.retryContent" class="retry-btn" @click="retryMessage(msg)">重试</a>
                </div>

                <!-- 掌握度变化卡片：批改回写的直接证据，"越用越懂你"看得见 -->
                <div v-if="msg.masteryDelta && msg.masteryDelta.length" class="mastery-delta">
                  <div class="mastery-delta-title">
                    <span>📈</span>
                    <span>掌握度已更新</span>
                  </div>
                  <div
                    v-for="d in msg.masteryDelta"
                    :key="d.knowledgeId"
                    class="mastery-delta-item"
                  >
                    <span class="delta-name">{{ d.knowledgeName || d.knowledgeId }}</span>
                    <span class="delta-values">
                      <template v-if="d.before != null">{{ d.before }}% → {{ d.after }}%</template>
                      <template v-else>首次记录 {{ d.after }}%</template>
                    </span>
                    <span class="delta-trend" :class="deltaTrend(d)">{{ deltaTrendText(d) }}</span>
                  </div>
                </div>

                <!-- RAG 引用来源：回答依据了资料库里的哪些材料，可追溯 -->
                <div v-if="msg.citations && msg.citations.length" class="citations">
                  <div class="citations-title">
                    <span>{{ citationsTitle(msg) }}</span>
                    <span class="citations-count">{{ msg.citations.length }}</span>
                  </div>
                  <div
                    v-for="c in msg.citations"
                    :key="(c.id ?? 'x') + '-' + c.index"
                    class="citation-card"
                    :class="{ linked: !!c.sourceUrl }"
                    @click="openCitation(msg, c)"
                  >
                    <div class="citation-head">
                      <span class="citation-index">[{{ c.index }}]</span>
                      <span class="citation-title">{{ c.title || '未命名资料' }}</span>
                      <span v-if="typeLabel(c.materialType)" class="citation-tag">{{
                        typeLabel(c.materialType)
                      }}</span>
                      <span v-if="c.difficulty" class="citation-tag">难度{{ c.difficulty }}</span>
                      <span
                        v-if="c.snippet"
                        class="citation-toggle"
                        @click.stop="toggleCitation(msg.id, c.index)"
                      >
                        {{ expandedCitations[msg.id + ':' + c.index] ? '收起' : '摘录' }}
                      </span>
                    </div>
                    <div v-if="c.source" class="citation-source">来源：{{ c.source }}</div>
                    <div
                      v-if="c.snippet && expandedCitations[msg.id + ':' + c.index]"
                      class="citation-snippet"
                    >
                      {{ c.snippet }}
                    </div>
                  </div>
                </div>
                <div v-if="msg.files && msg.files.length" class="msg-files">
                  <div v-for="(file, idx) in msg.files" :key="idx" class="file-chip">
                    <span class="file-name">{{ file.name }}</span>
                    <span class="file-size">{{ formatSize(file.size) }}</span>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- 已选文件预览 -->
          <div v-if="selectedFiles.length" class="selected-files">
            <div v-for="(file, idx) in selectedFiles" :key="idx" class="file-chip removable">
              <span class="file-name">{{ file.name }}</span>
              <span class="file-size">{{ formatSize(file.size) }}</span>
              <span class="remove-btn" @click="removeFile(idx)">×</span>
            </div>
          </div>

          <!-- 输入区 - 去圆角 -->
          <div class="chat-input">
            <input
              ref="fileInputRef"
              type="file"
              multiple
              accept=".pdf,.doc,.docx,.txt,.jpg,.png,.xlsx,.xls"
              style="display: none"
              @change="onFileSelected"
            />
            <a class="upload-btn" @click="fileInputRef?.click()" title="上传文件">+ 文件</a>
            <!-- 语音输入：按一次说一句，识别结果填入输入框（Chromium 系浏览器支持） -->
            <a
              v-if="sttSupported"
              class="mic-btn"
              :class="{ active: listening }"
              :title="listening ? '停止语音输入' : '语音输入'"
              @click="toggleListening"
            >
              🎤
            </a>
            <input
              class="text-input"
              v-model="userInput"
              placeholder="输入消息,或拖拽文件到聊天区上传..."
              :disabled="loading || isStreaming"
              @keyup.enter="handleSend"
            />
            <!-- 流式进行中：发送按钮切换为停止按钮，中断生成 -->
            <a v-if="isStreaming" class="send-btn stop-btn" @click="stopGeneration"> ■ 停止 </a>
            <a
              v-else
              class="send-btn"
              @click="handleSend"
              :class="{ disabled: loading || (!userInput.trim() && !selectedFiles.length) }"
            >
              {{ loading ? '发送中...' : '发送 →' }}
            </a>
          </div>
          <div class="speech-capability" :class="{ unavailable: !sttSupported }">
            <span v-if="sttSupported">语音输入与朗读由当前浏览器的 Web Speech 能力提供</span>
            <span v-else>当前浏览器不支持语音输入，请直接使用文字输入</span>
          </div>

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
import { ref, nextTick, onMounted, onBeforeUnmount, watch } from 'vue'
import { useStudentStore } from '@/stores/modules/student'
import { useChatStore } from '@/stores/modules/chat'
import { storeToRefs } from 'pinia'
import { useAuth } from '@/composables/useAuth'
import { useChatStream } from '@/composables/useChatStream'
import { useSpeech } from '@/composables/useSpeech'
import { renderMarkdown, linkCitations } from '@/utils/markdown'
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

const showSidebar = ref(true)
const userInput = ref('')
const isDragging = ref(false)
const selectedFiles = ref([])
const fileInputRef = ref(null)
const messageContainer = ref(null)

// 使用 storeToRefs 正确提取响应式引用
const { sessions, messages, loading, currentSessionId } = storeToRefs(chatStore)

onMounted(async () => {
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
  if (isStreaming.value) stopStream()
  if (sid === currentSessionId.value) return
  await chatStore.loadHistory(sid)
  scrollToBottom()
}

const newSession = () => {
  if (isStreaming.value) stopStream()
  chatStore.newSession()
  scrollToBottom()
}

// 离开页面时停止流式并释放连接
onBeforeUnmount(() => {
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

const formatTime = (time) => {
  if (!time) return ''
  const date = new Date(time)
  const now = new Date()
  const diff = now - date
  if (diff < 3600000) return Math.floor(diff / 60000) + '分钟前'
  if (diff < 86400000) return Math.floor(diff / 3600000) + '小时前'
  return date.toLocaleDateString()
}

const scrollToBottom = () => {
  nextTick(() => {
    if (messageContainer.value) {
      messageContainer.value.scrollTop = messageContainer.value.scrollHeight
    }
  })
}

// ===== RAG 引用来源展示 =====
// 引用摘录的展开状态：key 为 `消息ID:引用编号`
const expandedCitations = ref({})

// ===== 回答渲染：markdown + 行内引用徽标 =====
// assistant 消息经 marked 渲染并 DOMPurify 清洗；[n] 先替换为上标徽标再渲染，
// 与下方「参考来源」卡片编号一一对应。用户消息不走 v-html。
const renderAssistantContent = (msg) => {
  if (!msg || msg.role !== 'assistant') return ''
  return renderMarkdown(linkCitations(msg.content, msg.citations))
}

// ===== 掌握度变化卡片 =====
const deltaTrend = (d) => {
  if (d.before == null) return 'new'
  return d.after > d.before ? 'up' : d.after < d.before ? 'down' : 'flat'
}
const deltaTrendText = (d) => {
  const trend = deltaTrend(d)
  if (trend === 'new') return '新记录'
  if (trend === 'up') return `↑${d.after - d.before}`
  if (trend === 'down') return `↓${d.before - d.after}`
  return '持平'
}

// 正文里是否真的引用了来源（出现与引用列表匹配的 [n]）；
// 没有时把面板标题改为"本次检索过的资料"，避免"展示了引用却无标记"的观感矛盾
const citesInBody = (msg) => {
  if (!msg?.citations || !msg.citations.length) return false
  const known = new Set(msg.citations.map((c) => c.index))
  const regex = /\[(\d{1,3})\]/g
  let m
  while ((m = regex.exec(msg.content || '')) !== null) {
    if (known.has(parseInt(m[1], 10))) return true
  }
  return false
}
const citationsTitle = (msg) => (citesInBody(msg) ? '参考来源' : '本次检索过的资料')

const TYPE_LABELS = {
  READING: '阅读',
  LISTENING: '听力',
  GRAMMAR: '语法',
  TRANSCRIPT: '听力文稿'
}
const typeLabel = (type) => TYPE_LABELS[type] || ''

const MODE_LABELS = {
  HYBRID: '向量+关键词混合检索',
  VECTOR: '向量语义检索',
  KEYWORD: '关键词检索',
  FALLBACK_POPULAR: '热门资料兜底',
  EMPTY: '未检索到资料'
}
// 检索步骤详情 → 一行可读文本，让"怎么检的、命中几条"可见
const stepDetailText = (detail) => {
  if (!detail) return ''
  const mode = MODE_LABELS[detail.mode] || '资料检索'
  const query = detail.query ? `检索「${detail.query}」` : '检索资料库'
  const found = detail.found != null ? `命中 ${detail.found} 条` : ''
  return [query, mode, found].filter(Boolean).join(' · ')
}

const toggleCitation = (msgId, index) => {
  const key = msgId + ':' + index
  expandedCitations.value = { ...expandedCitations.value, [key]: !expandedCitations.value[key] }
}

const openCitation = (msg, c) => {
  if (c.sourceUrl) {
    window.open(c.sourceUrl, '_blank', 'noopener')
    return
  }
  toggleCitation(msg.id, c.index)
}

const formatSize = (bytes) => {
  if (!bytes) return ''
  if (bytes < 1024) return bytes + 'B'
  if (bytes < 1048576) return (bytes / 1024).toFixed(1) + 'KB'
  return (bytes / 1048576).toFixed(1) + 'MB'
}

// ===== 文件操作 =====
const onFileSelected = (e) => {
  const files = Array.from(e.target.files || [])
  addFiles(files)
  e.target.value = ''
}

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
    role: 'user',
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
        errorInfo: { message: error?.message || '文件发送失败，请稍后再试。' }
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
            update({ content: '', phase: `回答中断，正在自动重连（第 ${state.attempt + 1} 次）…` })
          } else if (state?.type === 'fallback') {
            // 降级答案以服务端完整回答为准；已有半截保留展示，不再累积
            accumulated = ''
            update({ phase: '正在切换备用回答通道…' })
          }
          scrollToBottom()
        },
        onDone: (response) => {
          currentSessionId.value = response?.sessionId || currentSessionId.value
          const answer = response?.content || response?.data?.content || ''
          update({
            content: answer || accumulated,
            state: 'done',
            phase: '',
            agentTrace: response?.agentTrace || [],
            citations: response?.citations || [],
            memoryInjected: response?.memoryInjected || false,
            contextSummary: response?.contextSummary || '',
            masteryDelta: response?.masteryDelta || []
          })
        }
      }
    })
  } catch (error) {
    if (error?.code === 'ABORTED') {
      // 用户停止：保留已生成内容
      update({ state: 'stopped', phase: '' })
    } else {
      update({
        state: 'error',
        phase: '',
        errorInfo: { code: error?.code, message: error?.message }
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

<style scoped lang="scss">
.chat-page {
  height: calc(100vh - 56px - 80px);
  overflow: hidden;
}

.chat-container {
  display: flex;
  height: 100%;
  max-width: 1200px;
  margin: 0 auto;
}

.chat-sidebar {
  width: 280px;
  border-right: 1px solid var(--border-light);
  background: var(--bg-page);
  display: flex;
  flex-direction: column;
  transition: transform 0.3s ease;

  &.sidebar-open {
    transform: translateX(0);
  }

  .sidebar-header {
    padding: 20px;
    border-bottom: 1px solid var(--border-light);
    display: flex;
    justify-content: space-between;
    align-items: center;

    h3 {
      font-size: 16px;
      font-weight: var(--fw-bold);
      color: var(--text-1);
      margin: 0;
      letter-spacing: var(--tracking-tight);
    }

    .new-session-btn {
      font-size: var(--fs-link);
      color: var(--text-1);
      cursor: pointer;
      text-decoration: underline;
      text-underline-offset: 2px;
      transition: var(--transition-fast);

      &:hover {
        color: var(--primary);
      }
    }
  }

  .session-list {
    flex: 1;
    overflow-y: auto;
    padding: 8px;
  }

  .session-item {
    padding: 12px;
    margin-bottom: 4px;
    border-radius: var(--radius-sm);
    cursor: pointer;
    transition: var(--transition-fast);
    display: flex;
    flex-direction: column;
    gap: 4px;

    &:hover {
      background: var(--bg-soft);
    }

    &.active {
      background: var(--bg-soft);
      border: 1px solid var(--text-1);
    }

    .session-title {
      font-size: var(--fs-small);
      color: var(--text-1);
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }

    .session-time {
      font-size: 11px;
      color: var(--text-3);
    }
  }
}

.chat-main {
  flex: 1;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.chat-card {
  height: 100%;
  background: var(--bg-card);
  border: 1px solid var(--border-light);
  border-radius: var(--radius-sm);
  display: flex;
  flex-direction: column;
  position: relative;
  overflow: hidden;
}

.chat-header {
  padding: 24px;
  border-bottom: 1px solid var(--border-light);
  background: var(--bg-page);
  display: flex;
  justify-content: space-between;
  align-items: flex-start;

  .header-left {
    flex: 1;
  }

  .toggle-sidebar {
    background: none;
    border: none;
    color: var(--text-2);
    cursor: pointer;
    padding: 8px;
    border-radius: var(--radius-sm);
    transition: var(--transition-fast);

    &:hover {
      background: var(--bg-soft);
      color: var(--text-1);
    }
  }

  .meeko-eyebrow {
    display: block;
    margin-bottom: 8px;
  }

  h2 {
    font-size: 26px;
    color: var(--text-1);
    margin: 0 0 6px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
    line-height: 1.2;
  }

  p {
    font-size: var(--fs-small);
    color: var(--text-3);
    margin: 0;
    line-height: 1.5;
  }
}

.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 32px 24px;
  position: relative;
  background: var(--bg-page);
}

.drag-overlay {
  position: absolute;
  inset: 0;
  background: rgba(0, 0, 238, 0.04);
  border: 2px dashed var(--primary);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  z-index: 10;
  color: var(--primary);
  font-size: var(--fs-small);
  font-weight: var(--fw-medium);
  pointer-events: none;
  animation: fadeIn 0.2s ease;
}

.message {
  display: flex;
  gap: 12px;
  margin-bottom: 24px;
  animation: fadeInUp 0.3s ease;

  .msg-role {
    flex-shrink: 0;
    width: 28px;
    height: 28px;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 11px;
    font-weight: var(--fw-bold);
    border-radius: var(--radius-sm);
    background: var(--bg-soft);
    color: var(--text-1);
  }

  &.user {
    flex-direction: row-reverse;

    .msg-role {
      background: var(--text-1);
      color: #fff;
    }
    .msg-content {
      align-items: flex-end;
      flex: 1;
      display: flex;
      flex-direction: column;
    }
    .msg-bubble {
      background: var(--text-1);
      color: #fff;
    }
  }

  .agent-live-hint,
  .agent-mini-hint {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    margin-bottom: 7px;
    padding: 5px 9px;
    border: 1px solid var(--border-light);
    border-radius: 6px;
    color: var(--text-3);
    background: var(--bg-page);
    font-size: 11px;
  }

  .agent-live-hint {
    color: #5b6472;
    border-color: #dbe3f0;
    background: #f7faff;
  }

  .agent-live-dot {
    width: 6px;
    height: 6px;
    border-radius: 50%;
    background: #3b82f6;
    box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.12);
    animation: agent-pulse 1.2s ease-in-out infinite;
  }

  @keyframes agent-pulse {
    50% {
      opacity: 0.35;
      transform: scale(0.75);
    }
  }

  &.assistant {
    .msg-bubble {
      background: transparent;
      color: var(--text-1);
      border: 1px solid var(--border-light);
    }
  }
}

.msg-content {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-width: 70%;
  flex: 1;
}

/* ===== Agent 决策过程可视化 ===== */
/* 让"AI 做了什么"可见——这是本项目区别于普通聊天工具的关键展示点 */
.agent-trace {
  border-left: 2px solid rgba(43, 109, 229, 0.25);
  padding: 6px 0 6px 10px;
  margin-bottom: 2px;
}

.agent-trace-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  color: #8a8f99;
  letter-spacing: 0.3px;
  margin-bottom: 4px;
}

.agent-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #2b6de5;
  animation: agentPulse 1.4s ease-in-out infinite;
}

@keyframes agentPulse {
  0%,
  100% {
    opacity: 0.35;
    transform: scale(0.85);
  }
  50% {
    opacity: 1;
    transform: scale(1);
  }
}

.agent-step {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  font-size: 12px;
  color: #646a73;
  padding: 2px 0;

  &.failed {
    color: #e5484d;
  }
}

.step-index {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 15px;
  height: 15px;
  border-radius: 50%;
  background: rgba(43, 109, 229, 0.1);
  color: #2b6de5;
  font-size: 10px;
  flex-shrink: 0;
}

.agent-step.failed .step-index {
  background: rgba(229, 72, 77, 0.1);
  color: #e5484d;
}

.step-label {
  flex: 1;
}

.step-cost {
  color: #b0b4ba;
  font-size: 11px;
}

.step-detail {
  flex-basis: 100%;
  margin: 1px 0 0 21px;
  font-size: 11px;
  color: #8a8f99;
}

/* ===== RAG 引用来源展示 ===== */
/* 让"回答依据了什么资料"可见：编号与正文 [n] 对应，卡片可展开摘录或跳转来源 */
.citations {
  display: flex;
  flex-direction: column;
  gap: 6px;
  border: 1px solid var(--border-light);
  background: var(--bg-page);
  padding: 8px 10px;
  border-radius: 6px;
}

.citations-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  color: #8a8f99;
  letter-spacing: 0.3px;
}

.citations-count {
  background: rgba(43, 109, 229, 0.1);
  color: #2b6de5;
  border-radius: 8px;
  padding: 0 6px;
  font-size: 10px;
  font-weight: 600;
}

.citation-card {
  border-top: 1px dashed var(--border-light);
  padding-top: 6px;
  font-size: 12px;
  color: #646a73;

  &:first-of-type {
    border-top: none;
    padding-top: 0;
  }

  &.linked {
    cursor: pointer;

    .citation-title:hover {
      color: #2b6de5;
    }
  }
}

.citation-head {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.citation-index {
  color: #2b6de5;
  font-weight: var(--fw-bold);
  flex-shrink: 0;
}

.citation-title {
  color: var(--text-1);
  font-weight: 500;
}

.citation-tag {
  font-size: 10px;
  color: #8a8f99;
  border: 1px solid var(--border-light);
  border-radius: 4px;
  padding: 0 4px;
  flex-shrink: 0;
}

.citation-toggle {
  margin-left: auto;
  font-size: 11px;
  color: #2b6de5;
  cursor: pointer;
  flex-shrink: 0;
}

.citation-source {
  margin-top: 2px;
  font-size: 11px;
  color: #8a8f99;
}

.citation-snippet {
  margin-top: 4px;
  font-size: 11px;
  color: #646a73;
  line-height: 1.6;
  background: #f7f8fa;
  padding: 6px 8px;
  border-radius: 4px;
}

/* 正文中的引用徽标：与来源卡片编号对应 */
.cite-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 14px;
  height: 14px;
  padding: 0 3px;
  margin: 0 2px;
  border-radius: 4px;
  background: rgba(43, 109, 229, 0.1);
  color: #2b6de5;
  font-size: 10px;
  font-weight: var(--fw-bold);
  vertical-align: super;
}

.memory-hint {
  display: inline-block;
  align-self: flex-start;
  font-size: 11px;
  color: #22a06b;
  background: rgba(34, 160, 107, 0.08);
  border-radius: 4px;
  padding: 2px 8px;
}

/* ===== Markdown 渲染（assistant 回答） ===== */
.markdown-body {
  white-space: normal; /* 覆盖 msg-bubble 的 pre-wrap，避免 HTML 源码换行产生多余空行 */

  p {
    margin: 0 0 8px;
    &:last-child {
      margin-bottom: 0;
    }
  }
  h1,
  h2,
  h3,
  h4 {
    margin: 10px 0 6px;
    font-weight: var(--fw-bold);
    line-height: 1.4;
    &:first-child {
      margin-top: 0;
    }
  }
  h1 {
    font-size: 16px;
  }
  h2 {
    font-size: 15px;
  }
  h3,
  h4 {
    font-size: 14px;
  }
  ul,
  ol {
    margin: 4px 0 8px;
    padding-left: 20px;
    li {
      margin: 2px 0;
    }
  }
  a {
    color: #2b6de5;
    text-decoration: underline;
    text-underline-offset: 2px;
  }
  strong {
    font-weight: var(--fw-bold);
  }
  code {
    padding: 1px 5px;
    border-radius: 4px;
    background: rgba(43, 109, 229, 0.08);
    color: #2b4a8f;
    font-size: 12px;
    font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', monospace;
  }
  pre {
    margin: 6px 0 8px;
    padding: 10px 12px;
    border-radius: 6px;
    background: #1f2430;
    overflow-x: auto;
    code {
      background: transparent;
      color: #e6e9f0;
      padding: 0;
      font-size: 12px;
    }
  }
  blockquote {
    margin: 6px 0;
    padding: 4px 10px;
    border-left: 3px solid rgba(43, 109, 229, 0.35);
    color: var(--text-3);
    background: var(--bg-soft);
  }
  table {
    // 宽表格在窄气泡里横向滚动，不撑破布局
    display: block;
    max-width: 100%;
    overflow-x: auto;
    border-collapse: collapse;
    margin: 6px 0 8px;
    font-size: 12px;
    th,
    td {
      border: 1px solid var(--border-light);
      padding: 4px 8px;
      text-align: left;
      white-space: nowrap;
    }
    th {
      background: var(--bg-soft);
      font-weight: var(--fw-bold);
    }
  }
  hr {
    border: none;
    border-top: 1px solid var(--border-light);
    margin: 8px 0;
  }
}

/* 流式进行中：末尾打字光标 */
.msg-bubble.streaming .markdown-body > :last-child::after {
  content: '▍';
  display: inline-block;
  margin-left: 2px;
  color: #2b6de5;
  animation: cursor-blink 0.9s step-end infinite;
  font-size: 12px;
}

@keyframes cursor-blink {
  50% {
    opacity: 0;
  }
}

/* ===== 终态：错误（可重试）与已停止 ===== */
.msg-error {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  border: 1px solid rgba(229, 72, 77, 0.35);
  background: rgba(229, 72, 77, 0.06);
  border-radius: var(--radius-sm);
  font-size: 12px;
  color: #c53537;

  .error-text {
    flex: 1;
  }
  .retry-btn {
    flex-shrink: 0;
    font-weight: var(--fw-bold);
    color: #2b6de5;
    cursor: pointer;
    text-decoration: underline;
    text-underline-offset: 2px;
  }
}

.msg-stopped {
  font-size: 11px;
  color: var(--text-3);
  background: var(--bg-soft);
  border-radius: 4px;
  padding: 3px 8px;
  align-self: flex-start;
}

/* ===== 语音多模态：朗读按钮 + 麦克风 ===== */
.msg-actions {
  margin-top: 2px;
}

.voice-btn {
  font-size: 11px;
  color: var(--text-3);
  cursor: pointer;
  user-select: none;

  &:hover {
    color: var(--text-1);
  }
}

.mic-btn {
  font-size: 14px;
  line-height: 1;
  cursor: pointer;
  user-select: none;
  padding: 6px 8px;
  border: 1px solid var(--border-light);
  border-radius: 999px;
  transition: var(--transition);
  filter: grayscale(0.6);
  opacity: 0.75;

  &:hover {
    border-color: var(--text-1);
    filter: none;
    opacity: 1;
  }

  &.active {
    filter: none;
    opacity: 1;
    border-color: #e5484d;
    background: rgba(229, 72, 77, 0.08);
    animation: mic-pulse 1.2s ease-in-out infinite;
  }
}

@keyframes mic-pulse {
  0%,
  100% {
    box-shadow: 0 0 0 0 rgba(229, 72, 77, 0.35);
  }
  50% {
    box-shadow: 0 0 0 5px rgba(229, 72, 77, 0);
  }
}

/* ===== 掌握度变化卡片 ===== */
.mastery-delta {
  align-self: flex-start;
  border: 1px solid rgba(34, 160, 107, 0.3);
  background: rgba(34, 160, 107, 0.06);
  border-radius: var(--radius-sm);
  padding: 8px 12px;
  font-size: 12px;
  max-width: 100%;

  .mastery-delta-title {
    display: flex;
    align-items: center;
    gap: 6px;
    font-weight: var(--fw-bold);
    color: #1d7d55;
    margin-bottom: 6px;
    font-size: 12px;
  }

  .mastery-delta-item {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 3px 0;
  }

  .delta-name {
    color: var(--text-1);
    font-weight: var(--fw-medium);
  }

  .delta-values {
    color: var(--text-2);
    font-variant-numeric: tabular-nums;
  }

  .delta-trend {
    font-weight: var(--fw-bold);
    font-variant-numeric: tabular-nums;
    &.up {
      color: #22a06b;
    }
    &.down {
      color: #e5484d;
    }
    &.flat {
      color: var(--text-3);
    }
    &.new {
      color: #2b6de5;
    }
  }
}

.msg-bubble {
  padding: 12px 16px;
  border-radius: var(--radius-sm);
  line-height: 1.6;
  font-size: var(--fs-small);
  white-space: pre-wrap;
  word-break: break-word;
  transition: var(--transition);

  &.typing {
    color: var(--text-3);
    display: flex;
    align-items: center;
    gap: 8px;
    border-color: var(--border-light);
  }
}

.typing-dots {
  display: inline-flex;
  gap: 4px;

  i {
    width: 6px;
    height: 6px;
    background: var(--text-3);
    border-radius: 50%;
    animation: blink 1.4s ease-in-out infinite;

    &:nth-child(2) {
      animation-delay: 0.2s;
    }
    &:nth-child(3) {
      animation-delay: 0.4s;
    }
  }
}

.msg-files {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.file-chip {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  background: var(--bg-soft);
  border-radius: var(--radius-sm);
  font-size: var(--fs-link);
  color: var(--text-2);
  border: 1px solid var(--border-light);

  .file-name {
    max-width: 160px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .file-size {
    color: var(--text-3);
    font-size: 11px;
  }

  &.removable {
    .remove-btn {
      cursor: pointer;
      color: var(--text-3);
      transition: var(--transition-fast);
      font-size: 14px;
      line-height: 1;
      &:hover {
        color: var(--danger);
      }
    }
  }
}

.selected-files {
  padding: 12px 24px;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  border-top: 1px solid var(--border-light);
  background: var(--bg-soft);
}

.chat-input {
  padding: 16px 24px;
  border-top: 1px solid var(--border-light);
  display: flex;
  align-items: center;
  gap: 16px;
  background: var(--bg-page);

  .upload-btn {
    flex-shrink: 0;
    font-size: 14px;
    font-weight: var(--fw-medium);
    color: var(--text-1);
    cursor: pointer;
    text-decoration: underline;
    text-underline-offset: 3px;
    transition: var(--transition-fast);

    &:hover {
      color: var(--primary);
    }
  }

  .text-input {
    flex: 1;
    padding: 10px 14px;
    border: 1px solid var(--border-light);
    border-radius: var(--radius-sm);
    background: var(--bg-page);
    font-size: var(--fs-small);
    color: var(--text-1);
    transition: var(--transition);

    &::placeholder {
      color: var(--text-3);
    }

    &:focus {
      outline: none;
      border-color: var(--text-1);
    }

    &:disabled {
      background: var(--bg-soft);
      cursor: not-allowed;
    }
  }

  .send-btn {
    flex-shrink: 0;
    font-size: 14px;
    font-weight: var(--fw-medium);
    color: var(--text-1);
    cursor: pointer;
    text-decoration: underline;
    text-underline-offset: 3px;
    transition: var(--transition-fast);

    &:hover {
      color: var(--primary);
    }

    &.disabled {
      color: var(--text-4);
      cursor: not-allowed;
      text-decoration: none;
      pointer-events: none;
    }

    /* 流式进行中的停止按钮：与"发送"形成同位切换 */
    &.stop-btn {
      color: #c53537;
      text-decoration: none;

      &:hover {
        color: #e5484d;
      }
    }
  }
}

.speech-capability {
  min-height: 28px;
  padding: 6px 16px 8px;
  color: var(--text-3);
  font-size: 11px;
  border-top: 1px solid var(--border-light);

  &.unavailable {
    color: #92400e;
  }
}

.login-mask {
  position: absolute;
  inset: 0;
  background: rgba(255, 255, 255, 0.96);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 20;

  .login-mask-content {
    text-align: center;
    animation: fadeInUp 0.4s ease;

    p {
      margin: 0 0 24px;
      font-size: var(--fs-body);
      color: var(--text-2);
    }
  }
}
</style>
