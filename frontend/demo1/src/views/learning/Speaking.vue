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
              : '当前浏览器不支持 Web Speech 语音识别，请使用支持的浏览器进行口语练习'
          }}
        </p>
      </div>

      <div class="speaking-content animate-fade-up">
        <!-- 话题提示 -->
        <section class="topic-section">
          <div class="topic-header">
            <span class="meeko-eyebrow">TOPIC</span>
            <a class="meeko-link" @click="generateNewTopic" v-if="!isRecording && !route.query.taskId && !submitting && !loading">换一题 →</a>
          </div>
          <TaskGenerating v-if="loading" title="AI 正在生成口语题目" compact />
          <p v-else class="topic-text">{{ topic }}</p>
          <p v-if="topicNotice" role="status">{{ topicNotice }}</p>
          <button v-if="!practiceId && !loading" class="meeko-link" @click="generateNewTopic">重新获取题目 →</button>
          <button v-if="topic" class="meeko-link" @click="toggleSpeak('example', topic)">朗读示例 / 停止</button>
          <p v-if="voiceWarning" role="status">{{ voiceWarning }}</p>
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
            :disabled="!supportSupported || !practiceId || loading || submitting || !!aiFeedback?.recordSaved"
            @click="toggleRecording"
          >
            {{ isRecording ? '停止录音 →' : '开始录音 →' }}
          </button>
          <p v-if="!supportSupported" class="recording-hint">
            语音转写由浏览器 Web Speech 提供，并非服务端语音识别
          </p>
        </section>

        <!-- 识别文字仅展示，不提供手动编辑入口 -->
        <section class="transcript-section">
          <span class="meeko-eyebrow">TRANSCRIPT · 识别文字</span>
          <p v-if="speechError" role="alert">{{ speechError }}</p>
          <div class="transcript-box" role="status" aria-live="polite">
            <span class="transcript-final">{{ finalText }}</span>
            <span v-if="!finalText" class="transcript-placeholder">开始录音后，识别出的文字会显示在这里</span>
          </div>
          <p class="recording-hint">识别文字仅供查看，如有误请重新录音。</p>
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
              <span class="stat-value">{{ formatTime(elapsedSeconds) }}</span>
            </div>
            <div class="stat">
              <span class="stat-label">语速</span>
              <span class="stat-value">{{ wpm }} WPM</span>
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
          <button class="meeko-btn" @click="submitEvaluation" :disabled="!canEvaluate">
            {{ submitting ? '评测中...' : 'AI 评测 →' }}
          </button>
          <a class="meeko-link retry-link" @click="resetRecording">重新录音</a>
        </section>

        <section v-if="aiFeedback" class="action-section">
          <button v-if="aiFeedback.recordSaved" class="meeko-btn" @click="finishTask">完成任务 →</button>
          <button v-else class="meeko-btn" :disabled="!canEvaluate" @click="submitEvaluation">
            {{ submitting ? '评测中...' : '保留回答，重新评测' }}
          </button>
          <a v-if="!route.query.taskId" class="meeko-link retry-link" @click="generateNewTopic">再来一次</a>
        </section>
      </div>

      <div class="back-link animate-fade-up">
        <a class="meeko-link" @click="$router.push('/learning/tasks')">← 返回学习中心</a>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useStudentStore } from '@/stores/modules/student'
import { usePlanStore } from '@/stores/modules/plan'
import { learningAPI } from '@/api/modules/learning'
import TaskGenerating from '@/components/learning/TaskGenerating.vue'
import { useSpeech } from '@/composables/useSpeech'
import { useStudyTimer } from '@/composables/useStudyTimer'
import { ElMessage } from 'element-plus'
import { resolveLearningMode, learningModeLabel } from '@/utils/learningTaskMode'

const route = useRoute()
const router = useRouter()
const userStore = useStudentStore()
const planStore = usePlanStore()

// Web Speech API 支持检测
const { sttSupported, listening: isRecording, speechError, startListening, stopListening, toggleSpeak, voiceWarning } = useSpeech({ lang: 'en-US', allowTextFallback: false })
const supportSupported = ref(sttSupported)
const studyTime = useStudyTimer()
const practiceId = ref('')

// 状态
const loading = ref(false)
const recordingComplete = ref(false)
const submitting = ref(false)
const evaluating = ref(false)
const aiFeedback = ref(null)
const topic = ref('')
const topicTranslation = ref('')
const topicNotice = ref('')
const currentTaskName = ref('')
const taskMode = computed(() => resolveLearningMode('SPEAKING', currentTaskName.value || route.query.taskName || ''))
const modeLabel = computed(() => learningModeLabel(taskMode.value))

// 识别文本
const finalText = ref('')
const elapsedSeconds = ref(0)
const canEvaluate = computed(() => sttSupported && !!practiceId.value && recordingComplete.value
  && !!finalText.value.trim() && !isRecording.value && !loading.value && !submitting.value && !aiFeedback.value?.recordSaved)

// 计时器
let timerInterval = null
let timerStart = 0
let recordingSession = 0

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

watch(isRecording, (recording) => {
  if (timerInterval) clearInterval(timerInterval)
  timerInterval = null
  if (recording) {
    timerStart = Date.now()
    timerInterval = setInterval(() => { elapsedSeconds.value = Math.floor((Date.now() - timerStart) / 1000) }, 250)
  } else {
    if (timerStart) elapsedSeconds.value = Math.floor((Date.now() - timerStart) / 1000)
    if (finalText.value.trim()) recordingComplete.value = true
  }
})
const startRecording = () => {
  if (!sttSupported || !practiceId.value || loading.value || submitting.value || aiFeedback.value?.recordSaved) return
  const session = ++recordingSession
  recordingComplete.value = false
  aiFeedback.value = null
  finalText.value = ''
  elapsedSeconds.value = 0
  startListening((text) => {
    if (session !== recordingSession) return
    finalText.value = text
    if (!isRecording.value) recordingComplete.value = true
  })
}
const stopRecording = () => { stopListening() }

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
  recordingSession++
  stopListening()
  finalText.value = ''
  timerStart = 0
  elapsedSeconds.value = 0
  recordingComplete.value = false
  aiFeedback.value = null
  evaluating.value = false
}

// 生成新话题
const generateNewTopic = async () => {
  if (loading.value || submitting.value) return
  loading.value = true
  try {
    const taskId = route.query.taskId
    const issued = taskId ? await learningAPI.startTask({ taskId: Number(taskId) }) : null
    if (issued?.taskTitle) currentTaskName.value = issued.taskTitle
    const res = issued ? { ...issued.material, practiceId: issued.practiceId } : await learningAPI.getSpeakingTopic(userStore.getUserId, currentTaskName.value || null)
    if (res?.topic) {
      resetRecording()
      practiceId.value = res.practiceId
      topic.value = res.topic
      topicTranslation.value = res.translation || ''
      topicNotice.value = res.message || ''
    }
  } catch (e) {
    console.error('生成话题失败:', e)
    topicNotice.value = '题目生成失败，当前内容已保留，请重新获取题目。'
    ElMessage.error('生成失败，请保留当前内容后重试')
  } finally {
    loading.value = false
  }
}

// 提交 AI 评测
const submitEvaluation = async () => {
  if (!canEvaluate.value) return
  recordingSession++
  submitting.value = true
  evaluating.value = true
  try {
    const res = await learningAPI.evaluateSpeaking({
      studentId: userStore.getUserId,
      taskId: route.query.taskId ? Number(route.query.taskId) : null,
      practiceId: practiceId.value,
      transcript: finalText.value.trim(),
      duration: studyTime.minutes(),
      wordCount: wordCount.value,
      durationSeconds: elapsedSeconds.value,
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

  // 从路由参数获取任务名称（URL 中直接传入）
  if (route.query.taskName) {
    currentTaskName.value = route.query.taskName
  }

  const taskId = route.query.taskId
  if (taskId || !practiceId.value) generateNewTopic()
})

onUnmounted(() => {
  if (timerInterval) clearInterval(timerInterval)
  stopListening()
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
.transcript-box {
  font-size: 16px;
  line-height: 1.8;
  color: var(--text-1);
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.transcript-final {
  color: var(--text-1);
}
.transcript-placeholder {
  color: var(--text-3);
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
