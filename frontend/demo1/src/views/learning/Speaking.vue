<template>
  <div class="speaking-page tasks-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">SPEAKING</span>
        <h1>口语陪练</h1>
        <p>
          {{
            supportSupported
              ? `${modeLabel} · 浏览器完成语音转写后，AI 根据转写文本给出表达反馈`
              : '当前浏览器不支持语音转写，可改用文字输入完成表达练习'
          }}
        </p>
      </div>

      <div class="speaking-content animate-fade-up">
        <!-- 话题提示 -->
        <section class="topic-section">
          <div class="topic-header">
            <span class="meeko-eyebrow">TOPIC</span>
            <a class="meeko-link" @click="generateNewTopic" v-if="!isRecording">换一题 →</a>
          </div>
          <p class="topic-text">{{ topic }}</p>
          <p v-if="topicTranslation" class="topic-translation">{{ topicTranslation }}</p>
        </section>

        <!-- 录音控制 -->
        <section class="recorder-section">
          <div class="timer-display" :class="{ 'timer-active': isRecording }">
            {{ formatTime(elapsedSeconds) }}
          </div>
          <button
            class="meeko-btn record-btn"
            :class="{ 'meeko-btn-recording': isRecording }"
            :disabled="!supportSupported || submitting"
            @click="toggleRecording"
          >
            {{ isRecording ? '停止录音 →' : '开始录音 →' }}
          </button>
          <p v-if="!supportSupported" class="recording-hint">
            语音转写由浏览器 Web Speech 提供，并非服务端语音识别
          </p>
        </section>

        <section v-if="!supportSupported" class="transcript-section">
          <span class="meeko-eyebrow">TEXT FALLBACK</span>
          <textarea
            v-model="finalText"
            class="text-fallback"
            rows="6"
            placeholder="输入你对当前口语题目的英文回答"
          ></textarea>
          <button class="meeko-btn" :disabled="!finalText.trim()" @click="useTextFallback">
            使用文字回答评测 →
          </button>
        </section>

        <!-- 实时转写 -->
        <section v-if="finalText || interimText" class="transcript-section">
          <span class="meeko-eyebrow">TRANSCRIPT</span>
          <div class="transcript-box">
            <span class="transcript-final">{{ finalText }}</span>
            <span v-if="interimText" class="transcript-interim">{{ interimText }}</span>
          </div>
        </section>

        <!-- 统计面板 -->
        <section v-if="recordingComplete" class="stats-section">
          <div class="stat-row">
            <div class="stat">
              <span class="stat-label">单词数</span>
              <span class="stat-value">{{ wordCount }}</span>
            </div>
            <div class="stat">
              <span class="stat-label">时长</span>
              <span class="stat-value">{{ textMode ? '未录音' : formatTime(elapsedSeconds) }}</span>
            </div>
            <div class="stat">
              <span class="stat-label">语速</span>
              <span class="stat-value">{{ textMode ? '不适用' : wpm + ' WPM' }}</span>
            </div>
          </div>
          <!-- 加载中状态 -->
          <div v-if="evaluating" class="evaluating-hint">
            <span>AI 正在根据转写文本评估表达…</span>
          </div>
        </section>

        <!-- AI 评估反馈 -->
        <section v-if="aiFeedback" class="feedback-section">
          <span class="meeko-eyebrow">AI EVALUATION</span>
          <p>仅评价转写文本的语法、词汇与表达组织，不包含发音或声学评测。</p>
          <div class="feedback-grid">
            <div class="feedback-item">
              <span class="item-label">文本连贯性</span>
              <span class="item-score">{{ aiFeedback.fluency ?? '暂无' }}</span>
            </div>
            <div class="feedback-item">
              <span class="item-label">语法</span>
              <span class="item-score">{{ aiFeedback.grammar ?? '暂无' }}</span>
            </div>
            <div class="feedback-item">
              <span class="item-label">词汇</span>
              <span class="item-score">{{ aiFeedback.vocabulary ?? '暂无' }}</span>
            </div>
          </div>
          <div class="overall-score">
            <span class="overall-label">文本表达评分</span>
            <span class="overall-value">{{ aiFeedback.overallScore ?? '暂无' }}</span>
          </div>
          <div class="feedback-suggestion">
            <span class="meeko-eyebrow">SUGGESTION</span>
            <p>{{ aiFeedback.suggestion }}</p>
            <p v-if="aiFeedback.saveMessage" role="status">{{ aiFeedback.saveMessage }}</p>
          </div>
        </section>

        <!-- 操作按钮 -->
        <section v-if="recordingComplete && !evaluating && !aiFeedback" class="action-section">
          <button class="meeko-btn" @click="submitEvaluation" :disabled="submitting">
            {{ submitting ? '评测中...' : 'AI 评测 →' }}
          </button>
          <a class="meeko-link retry-link" @click="resetRecording">重新录音</a>
        </section>

        <section v-if="aiFeedback" class="action-section">
          <button v-if="aiFeedback.recordSaved" class="meeko-btn" @click="finishTask">完成任务 →</button>
          <button v-else class="meeko-btn" :disabled="submitting" @click="submitEvaluation">
            {{ submitting ? '评测中...' : '保留回答，重新评测' }}
          </button>
          <a class="meeko-link retry-link" @click="resetRecording">再来一次</a>
        </section>
      </div>

      <div class="back-link animate-fade-up">
        <a class="meeko-link" @click="$router.push('/learning/tasks')">← 返回学习中心</a>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useStudentStore } from '@/stores/modules/student'
import { usePlanStore } from '@/stores/modules/plan'
import { learningAPI } from '@/api/modules/learning'
import { ElMessage } from 'element-plus'
import { resolveLearningMode, learningModeLabel } from '@/utils/learningTaskMode'

const route = useRoute()
const router = useRouter()
const userStore = useStudentStore()
const planStore = usePlanStore()

// Web Speech API 支持检测
const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition
const supportSupported = ref(!!SpeechRecognition)

// 状态
const loading = ref(false)
const isRecording = ref(false)
const recordingComplete = ref(false)
const submitting = ref(false)
const textMode = ref(false)
const evaluating = ref(false)
const aiFeedback = ref(null)
const topic = ref('Describe your favorite hobby and explain why you enjoy it.')
const topicTranslation = ref('')
const currentTaskName = ref('')
const taskMode = computed(() => resolveLearningMode('SPEAKING', currentTaskName.value || route.query.taskName || ''))
const modeLabel = computed(() => learningModeLabel(taskMode.value))

// 识别文本
const finalText = ref('')
const interimText = ref('')
const elapsedSeconds = ref(0)

// 计时器
let timerInterval = null
let timerStart = 0

// 识别器实例
let recognition = null

// 计算属性
const wordCount = computed(() => {
  const text = finalText.value.trim()
  if (!text) return 0
  return text.split(/\s+/).filter((w) => w.length > 0).length
})

const wpm = computed(() => {
  if (elapsedSeconds.value === 0) return 0
  return Math.round(wordCount.value / (elapsedSeconds.value / 60))
})

const formatTime = (seconds) => {
  const m = Math.floor(seconds / 60)
    .toString()
    .padStart(2, '0')
  const s = (seconds % 60).toString().padStart(2, '0')
  return `${m}:${s}`
}

const useTextFallback = () => {
  if (!finalText.value.trim()) return
  recordingComplete.value = true
  textMode.value = true
  elapsedSeconds.value = 0
}

// 初始化识别器
const initRecognition = () => {
  if (!SpeechRecognition) return

  recognition = new SpeechRecognition()
  recognition.lang = 'en-US'
  recognition.continuous = true
  recognition.interimResults = true
  recognition.maxAlternatives = 1

  recognition.onstart = () => {
    isRecording.value = true
    timerStart = Date.now()
    timerInterval = setInterval(() => {
      elapsedSeconds.value = Math.floor((Date.now() - timerStart) / 1000)
    }, 250)
  }

  recognition.onresult = (event) => {
    let finalTranscript = ''
    let interimTranscript = ''

    for (let i = event.resultIndex; i < event.results.length; i++) {
      const result = event.results[i]
      const alternative = result?.[0]
      if (!alternative?.transcript) continue
      const transcript = alternative.transcript
      if (event.results[i].isFinal) {
        finalTranscript += transcript
      } else {
        interimTranscript += transcript
      }
    }

    if (finalTranscript) {
      finalText.value += finalTranscript + ' '
    }
    interimText.value = interimTranscript
  }

  recognition.onerror = (event) => {
    console.error('语音识别错误:', event.error)
    if (event.error === 'not-allowed' || event.error === 'service-not-allowed') {
      ElMessage.error('请允许麦克风权限')
      stopRecording()
    }
  }

  recognition.onend = () => {
    if (isRecording.value) {
      try {
        recognition.start()
      } catch (e) { /* 语音识别状态切换失败可忽略 */ }
    }
  }
}

// 开始录音
const startRecording = () => {
  if (!recognition) initRecognition()
  finalText.value = ''
  interimText.value = ''
  elapsedSeconds.value = 0
  recordingComplete.value = false
  aiFeedback.value = null
  evaluating.value = false

  try {
    recognition.start()
  } catch (e) {
    console.error('启动识别失败:', e)
    ElMessage.error('无法启动语音识别')
  }
}

// 停止录音
const stopRecording = () => {
  isRecording.value = false
  if (timerInterval) {
    clearInterval(timerInterval)
    timerInterval = null
  }
  if (recognition) {
    try {
      recognition.stop()
    } catch (e) { /* 语音识别状态切换失败可忽略 */ }
  }
  interimText.value = ''
  recordingComplete.value = true
}

// 切换录音
const toggleRecording = () => {
  if (isRecording.value) {
    stopRecording()
  } else {
    startRecording()
  }
}

// 重置录音
const resetRecording = () => {
  textMode.value = false
  finalText.value = ''
  interimText.value = ''
  elapsedSeconds.value = 0
  recordingComplete.value = false
  aiFeedback.value = null
  evaluating.value = false
}

// 生成新话题
const generateNewTopic = async () => {
  loading.value = true
  try {
    const res = await learningAPI.getSpeakingTopic(
      userStore.getUserId,
      currentTaskName.value || null
    )
    if (res?.topic) {
      topic.value = res.topic
      topicTranslation.value = res.translation || ''
    }
  } catch (e) {
    console.error('生成话题失败:', e)
    const fallbackTopics = {
      PICTURE_DESCRIPTION: ['Describe the people, objects, and actions in the picture.'],
      ROLE_PLAY: ['Role-play a conversation with a classmate about making weekend plans.'],
      RETELLING: ['Retell the main events of a short story in the correct order.'],
      TOPIC_RESPONSE: ['Describe your favorite hobby and explain why you enjoy it.']
    }
    const choices = fallbackTopics[taskMode.value] || fallbackTopics.TOPIC_RESPONSE
    topic.value = choices[Math.floor(Math.random() * choices.length)]
    topicTranslation.value = ''
  } finally {
    loading.value = false
  }
}

// 提交 AI 评测
const submitEvaluation = async () => {
  if (!finalText.value.trim()) {
    ElMessage.warning('没有检测到语音内容，请录音后再评测')
    return
  }
  submitting.value = true
  evaluating.value = true
  try {
    const res = await learningAPI.evaluateSpeaking({
      studentId: userStore.getUserId,
      taskId: route.query.taskId ? Number(route.query.taskId) : null,
      transcript: finalText.value.trim(),
      wordCount: wordCount.value,
      durationSeconds: textMode.value ? null : elapsedSeconds.value,
      topic: topic.value
    })
    if (res) {
      aiFeedback.value = {
        pronunciation: res.pronunciation ?? null,
        fluency: res.fluency ?? null,
        grammar: res.grammar ?? null,
        vocabulary: res.vocabulary ?? null,
        overallScore: res.overallScore ?? null,
        suggestion: res.suggestion || '暂无建议',
        recordSaved: res.recordSaved === true,
        saveMessage: res.saveMessage || ''
      }
      if (res.degraded) ElMessage.warning('评价服务暂不可用，回答已保留')
      else if (!res.recordSaved) ElMessage.warning(res.saveMessage || '学习记录未保存，请重试')
      else ElMessage.success('文本表达评价完成，学习记录已保存')
    }
  } catch (e) {
    console.error('AI评测失败:', e)
    ElMessage.error('AI评测失败，请重试')
  } finally {
    submitting.value = false
    evaluating.value = false
  }
}

// 完成任务
const finishTask = () => {
  if (!aiFeedback.value?.recordSaved) return
  const slot = route.query.slot
  const moduleId = route.query.moduleId
  if (slot && moduleId) {
    planStore.setItemComplete(slot, moduleId, true)
  }
  router.push('/learning/tasks')
}

onMounted(async () => {
  if (supportSupported.value) {
    initRecognition()
  }

  // 从路由参数获取任务名称（URL 中直接传入）
  if (route.query.taskName) {
    currentTaskName.value = route.query.taskName
  }

  const taskId = route.query.taskId
  if (taskId) {
    loading.value = true
    try {
      const result = await learningAPI.startTask({
        studentId: userStore.getUserId,
        taskId: Number(taskId)
      })
      if (result?.instruction) {
        topic.value = result.instruction
        topicTranslation.value = ''
      }
      if (result?.material) {
        topic.value = result.material
        topicTranslation.value = ''
      }
      if (result?.taskTitle) {
        currentTaskName.value = result.taskTitle
      }
    } catch (error) {
      console.error('加载失败:', error)
    } finally {
      loading.value = false
    }
  }

  // 页面首次加载时，用学情 + taskName 生成初始话题
  if (!taskId) {
    generateNewTopic()
  }
})

onUnmounted(() => {
  if (timerInterval) clearInterval(timerInterval)
  if (recognition) {
    try {
      recognition.abort()
    } catch (e) { /* 语音识别状态切换失败可忽略 */ }
  }
})
</script>

<style scoped lang="scss">
.speaking-page {
  padding: 48px 24px;
  background: var(--bg-page);
  min-height: calc(100vh - 56px);
  display: flex;
  align-items: center;
  justify-content: center;
}
.page-wrap {
  max-width: 800px;
  margin: 0 auto;
  width: 100%;
}
.page-head {
  margin-bottom: 48px;
  text-align: center;
  .meeko-eyebrow {
    display: block;
    margin-bottom: 12px;
  }
  h1 {
    font-size: var(--fs-h2);
    color: var(--text-1);
    margin-bottom: 12px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-h2);
    line-height: 1.1;
  }
  p {
    font-size: var(--fs-body);
    color: var(--text-3);
  }
}

.speaking-content {
  border: 1px solid var(--border-light);
  border-radius: var(--radius-md);
  padding: 48px 40px;
  text-align: center;
}

.topic-section {
  margin-bottom: 32px;
  padding-bottom: 24px;
  border-bottom: 1px solid var(--border-light);
  .topic-header {
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-bottom: 12px;
  }
  .meeko-eyebrow {
    display: block;
  }
  .topic-text {
    font-size: 18px;
    color: var(--text-1);
    font-style: italic;
    margin: 0;
    line-height: 1.6;
    font-weight: var(--fw-medium);
  }
  .topic-translation {
    font-size: 14px;
    color: var(--text-3);
    line-height: 1.7;
    margin: 10px 0 0;
  }
}

.recorder-section {
  margin-bottom: 28px;
}
.timer-display {
  font-size: 48px;
  font-weight: var(--fw-heavy);
  font-variant-numeric: tabular-nums;
  letter-spacing: var(--tracking-tight);
  color: var(--text-1);
  margin-bottom: 24px;
  transition: var(--transition);
  &.timer-active {
    color: var(--text-1);
  }
}
.record-btn {
  min-width: 200px;
}
.meeko-btn-recording {
  background: var(--text-1);
  border-color: var(--text-1);
  color: var(--bg-page);
}
.recording-hint {
  margin-top: 12px;
  color: var(--text-3);
  font-size: var(--fs-small);
}

.transcript-section {
  margin-bottom: 28px;
  padding: 20px;
  border: 1px solid var(--border-light);
  text-align: left;
  .meeko-eyebrow {
    display: block;
    margin-bottom: 12px;
  }
}
.text-fallback {
  display: block;
  width: 100%;
  margin-bottom: 14px;
  padding: 12px;
  resize: vertical;
  border: 1px solid var(--border-light);
  background: var(--bg-page);
  color: var(--text-1);
  font: inherit;
  line-height: 1.6;

  &:focus {
    outline: none;
    border-color: var(--text-1);
  }
}
.transcript-box {
  font-size: 16px;
  line-height: 1.8;
  color: var(--text-1);
}
.transcript-final {
  color: var(--text-1);
}
.transcript-interim {
  color: var(--text-3);
  font-style: italic;
}

.stats-section {
  margin-bottom: 28px;
  padding-bottom: 24px;
  border-bottom: 1px solid var(--border-light);
}
.stat-row {
  display: flex;
  justify-content: center;
  gap: 48px;
}
.stat {
  display: flex;
  flex-direction: column;
  gap: 6px;
  align-items: center;
  .stat-label {
    font-size: 11px;
    letter-spacing: 0.18em;
    font-weight: var(--fw-heavy);
    color: var(--text-3);
  }
  .stat-value {
    font-size: 24px;
    font-weight: var(--fw-heavy);
    color: var(--text-1);
    font-variant-numeric: tabular-nums;
  }
}
.evaluating-hint {
  margin-top: 20px;
  padding: 12px;
  border: 1px solid var(--border-light);
  font-size: 14px;
  color: var(--text-3);
}

.feedback-section {
  text-align: left;
  padding-bottom: 24px;
  border-bottom: 1px solid var(--border-light);
  .meeko-eyebrow {
    display: block;
    margin-bottom: 20px;
  }
}
.feedback-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 24px;
}
.feedback-item {
  text-align: center;
  padding: 16px;
  border: 1px solid var(--border-light);
  .item-label {
    display: block;
    font-size: 11px;
    letter-spacing: 0.18em;
    font-weight: var(--fw-heavy);
    color: var(--text-3);
    margin-bottom: 8px;
  }
  .item-score {
    font-size: 28px;
    font-weight: var(--fw-heavy);
    color: var(--text-1);
    font-variant-numeric: tabular-nums;
  }
}
.overall-score {
  text-align: center;
  padding: 20px 0;
  margin-bottom: 20px;
  border-top: 1px solid var(--border-light);
  border-bottom: 1px solid var(--border-light);
  .overall-label {
    display: block;
    font-size: 11px;
    letter-spacing: 0.18em;
    font-weight: var(--fw-heavy);
    color: var(--text-3);
    margin-bottom: 8px;
  }
  .overall-value {
    font-size: 48px;
    font-weight: var(--fw-heavy);
    color: var(--text-1);
    font-variant-numeric: tabular-nums;
  }
}
.feedback-suggestion {
  margin-bottom: 8px;
  .meeko-eyebrow {
    display: block;
    margin-bottom: 12px;
  }
  p {
    font-size: 15px;
    color: var(--text-2);
    line-height: 1.8;
    margin: 0;
  }
}

.action-section {
  padding-top: 24px;
  .meeko-btn {
    display: block;
    margin: 0 auto;
  }
  .retry-link {
    display: block;
    margin-top: 16px;
    text-align: center;
    font-size: var(--fs-link);
  }
}

.back-link {
  margin-top: 32px;
  text-align: center;
}
</style>
