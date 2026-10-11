<template>
  <div class="listening-page tasks-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">LISTENING</span>
        <h1>听力训练</h1>
        <p>{{ modeLabel }} · 选择音频，听取内容后完成专项训练</p>
      </div>

      <!-- 材料列表 -->
      <div class="selection-section animate-fade-up" v-if="!currentMaterial">
        <div class="filter-row">
          <select v-model="selectedYear" class="form-select" @change="onYearChange">
            <option v-for="y in years" :key="y" :value="y">{{ y }}年</option>
          </select>
        </div>
        <div class="materials-list">
          <div
            v-for="m in filteredMaterials"
            :key="m.id"
            class="material-item"
            @click="openMaterial(m)"
          >
            <span class="item-title">{{ m.title }}</span>
            <span class="item-arrow">→</span>
          </div>
          <div v-if="!filteredMaterials.length" class="empty-hint">暂无听力材料</div>
        </div>
      </div>

      <!-- 训练区域 -->
      <div class="listening-content animate-fade-up" v-else>
        <!-- 顶部 -->
        <div class="content-head">
          <a class="meeko-link" @click="backToList">← 返回列表</a>
          <span class="head-title">{{ currentMaterial.title }}</span>
        </div>

        <!-- 音频播放器 -->
        <div class="player-section">
          <audio
            ref="audioRef"
            :src="audioUrl"
            @timeupdate="onTimeUpdate"
            @ended="onAudioEnded"
            @loadedmetadata="onLoadedMetadata"
            preload="auto"
          ></audio>
          <div class="player-controls">
            <button class="meeko-btn player-btn" @click="togglePlay" :disabled="audioLoading">
              <span v-if="audioLoading">加载中...</span>
              <span v-else-if="isPlaying">暂停</span>
              <span v-else>播放音频 →</span>
            </button>
            <div class="player-progress">
              <div class="progress-bar" @click="seekAudio">
                <div class="progress-fill" :style="{ width: progressPercent + '%' }"></div>
              </div>
              <span class="time-display"
                >{{ formatTime(currentTime) }} / {{ formatTime(duration) }}</span
              >
            </div>
          </div>
          <div class="player-actions">
            <button class="meeko-link" @click="restartAudio" :disabled="!duration">重播</button>
            <span class="play-count">已播放 {{ playCount }} 次</span>
          </div>
        </div>

        <!-- 题目生成中 -->
        <div class="loading-questions" v-if="generatingQuestions">
          <span class="meeko-eyebrow">GENERATING</span>
          <p>AI 正在生成听力题目...</p>
        </div>

        <!-- 选择题 -->
        <div class="questions-section" v-else-if="questions.length && !showResult">
          <span class="meeko-eyebrow">QUESTIONS</span>
          <p class="questions-hint">播放音频后，选择每道题的正确答案</p>

          <div v-for="(q, idx) in questions" :key="q.questionId" class="question-item">
            <div class="q-stem">
              <span class="q-no">{{ String(idx + 1).padStart(2, '0') }}</span>
              <span>{{ q.stem }}</span>
            </div>
            <div class="q-options">
              <label
                v-for="(opt, oi) in q.options"
                :key="oi"
                class="option-item"
                :class="{ selected: answers[idx] === extractLetter(opt) }"
                @click="answers[idx] = extractLetter(opt)"
              >
                <span class="opt-letter">{{ extractLetter(opt) }}</span>
                <span class="opt-text">{{ opt.replace(/^[A-D]\.\s*/, '') }}</span>
              </label>
            </div>
          </div>
        </div>

        <!-- 结果展示 -->
        <div class="result-section" v-if="showResult">
          <span class="meeko-eyebrow">RESULT</span>
          <div class="result-score">
            <span class="score-num">{{ result.score }}</span>
            <span class="score-label">/ 100</span>
          </div>
          <div class="result-meta">正确 {{ result.correctCount }} / {{ result.totalCount }} 题</div>
          <div class="result-feedback" v-if="result.aiFeedback">
            <p>{{ result.aiFeedback }}</p>
          </div>
          <div class="result-weak" v-if="weakPoints.length">
            <span class="meeko-eyebrow">薄弱点</span>
            <div class="weak-tags">
              <span v-for="wp in weakPoints" :key="wp" class="meeko-pill">{{ wp }}</span>
            </div>
          </div>
          <div class="result-actions">
            <button class="meeko-btn" @click="retryQuestions">再做一次</button>
            <button class="meeko-btn btn-outline" @click="backToList">返回列表</button>
          </div>
        </div>

        <!-- 操作按钮 -->
        <div class="action-row" v-if="questions.length && !showResult">
          <button class="meeko-btn" @click="submitAnswers" :disabled="submitting || !allAnswered">
            {{ submitting ? '提交中...' : '提交答案 →' }}
          </button>
          <span class="answered-hint" v-if="!allAnswered">
            已答 {{ answeredCount }} / {{ questions.length }} 题
          </span>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { useStudentStore } from '@/stores/modules/student'
import { usePlanStore } from '@/stores/modules/plan'
import { learningAPI } from '@/api/modules/learning'
import { ElMessage } from 'element-plus'
import { resolveLearningMode, learningModeLabel } from '@/utils/learningTaskMode'

const route = useRoute()
const userStore = useStudentStore()
const planStore = usePlanStore()
const taskName = String(route.query.taskName || '英语听力练习')
const taskMode = resolveLearningMode('LISTENING', taskName)
const modeLabel = learningModeLabel(taskMode)

const loading = ref(false)
const audioLoading = ref(false)
const isPlaying = ref(false)
const submitting = ref(false)
const playCount = ref(0)
const currentTime = ref(0)
const duration = ref(0)
const progressPercent = ref(0)
const audioRef = ref(null)
const generatingQuestions = ref(false)

const years = ref([])
const materials = ref([])
const selectedYear = ref('')
const currentMaterial = ref(null)
const questions = ref([])
const answers = ref([])
const showResult = ref(false)
const result = ref({})
const weakPoints = ref([])

const filteredMaterials = computed(() => {
  if (!selectedYear.value) return materials.value
  return materials.value.filter((m) => m.title.includes(selectedYear.value + '年'))
})

const audioUrl = computed(() => {
  if (!currentMaterial.value) return ''
  return currentMaterial.value.audioUrl
})

const answeredCount = computed(() => answers.value.filter((a) => a !== null && a !== '').length)
const allAnswered = computed(
  () => questions.value.length > 0 && answeredCount.value === questions.value.length
)

onMounted(async () => {
  await loadYears()
  const taskId = route.query.taskId
  if (taskId) {
    await loadTaskData(taskId)
  }
})

function extractLetter(opt) {
  if (!opt) return ''
  const m = opt.match(/^([A-D])/)
  return m ? m[1] : ''
}

async function loadYears() {
  try {
    const res = await learningAPI.getListeningYears()
    years.value = Array.isArray(res) ? res : res?.data || []
    if (years.value.length) {
      selectedYear.value = years.value[0]
      await loadMaterials()
    }
  } catch (e) {
    console.error('加载年份失败:', e)
  }
}

async function loadMaterials() {
  try {
    const res = await learningAPI.getListeningMaterials('CET4')
    materials.value = Array.isArray(res) ? res : res?.data || []
  } catch (e) {
    console.error('加载材料失败:', e)
  }
}

async function loadTaskData(taskId) {
  loading.value = true
  try {
    const result = await learningAPI.startTask({
      studentId: userStore.getUserId,
      taskId: Number(taskId)
    })
    if (result?.questions) {
      questions.value = result.questions
      answers.value = new Array(result.questions.length).fill(null)
    }
    if (result?.material) {
      currentMaterial.value = { title: result.taskTitle || '听力任务', audioUrl: '' }
    }
  } catch (e) {
    console.error('加载任务失败:', e)
  } finally {
    loading.value = false
  }
}

function onYearChange() {
  currentMaterial.value = null
}

async function openMaterial(material) {
  loading.value = true
  try {
    const res = await learningAPI.getMaterialDetail(material.id)
    currentMaterial.value = res && res.id ? res : res?.data || material
    isPlaying.value = false
    playCount.value = 0
    currentTime.value = 0
    duration.value = 0
    progressPercent.value = 0
    showResult.value = false
    questions.value = []
    answers.value = []

    // 生成 AI 听力题目
    generatingQuestions.value = true
    try {
      const qRes = await learningAPI.generateListeningQuestions({
        title: currentMaterial.value.title,
        taskName,
        category: 'CET4',
        studentId: userStore.getUserId
      })
      const qs = qRes?.questions || qRes?.data?.questions || []
      questions.value = qs
      answers.value = new Array(qs.length).fill(null)
    } catch (e) {
      console.error('生成题目失败:', e)
      ElMessage.warning('题目生成失败，请重试')
    } finally {
      generatingQuestions.value = false
    }
  } catch (e) {
    console.error('加载材料失败:', e)
    ElMessage.error('加载失败')
  } finally {
    loading.value = false
  }
}

function backToList() {
  currentMaterial.value = null
  isPlaying.value = false
  if (audioRef.value) {
    audioRef.value.pause()
    audioRef.value.currentTime = 0
  }
  questions.value = []
  answers.value = []
  showResult.value = false
  result.value = {}
}

function retryQuestions() {
  showResult.value = false
  result.value = {}
  answers.value = new Array(questions.value.length).fill(null)
}

function togglePlay() {
  if (!audioRef.value) return
  if (isPlaying.value) {
    audioRef.value.pause()
    isPlaying.value = false
  } else {
    audioLoading.value = true
    audioRef.value
      .play()
      .then(() => {
        isPlaying.value = true
        playCount.value++
      })
      .catch((e) => {
        console.error('播放失败:', e)
        ElMessage.error('音频播放失败')
      })
      .finally(() => {
        audioLoading.value = false
      })
  }
}

function onTimeUpdate() {
  if (!audioRef.value) return
  currentTime.value = audioRef.value.currentTime
  duration.value = audioRef.value.duration || 0
  progressPercent.value = duration.value > 0 ? (currentTime.value / duration.value) * 100 : 0
}

function onLoadedMetadata() {
  if (audioRef.value) {
    duration.value = audioRef.value.duration || 0
  }
}

function onAudioEnded() {
  isPlaying.value = false
  currentTime.value = 0
  progressPercent.value = 0
}

function seekAudio(e) {
  if (!audioRef.value || !duration.value) return
  const bar = e.currentTarget
  const rect = bar.getBoundingClientRect()
  const percent = (e.clientX - rect.left) / rect.width
  audioRef.value.currentTime = percent * duration.value
}

function restartAudio() {
  if (!audioRef.value) return
  audioRef.value.currentTime = 0
  currentTime.value = 0
  progressPercent.value = 0
  if (!isPlaying.value) {
    togglePlay()
  }
}

function formatTime(seconds) {
  if (!seconds || isNaN(seconds)) return '00:00'
  const m = Math.floor(seconds / 60)
  const s = Math.floor(seconds % 60)
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
}

async function submitAnswers() {
  if (!allAnswered.value) return
  submitting.value = true
  try {
    const taskId = route.query.taskId
    const answerList = answers.value.map((a, i) => extractLetter(a))

    if (taskId) {
      // 任务模式：通过 submitTask 提交
      const submitRes = await learningAPI.submitTask({
        studentId: userStore.getUserId,
        taskId: Number(taskId),
        duration: Math.round(duration.value / 60) || 15,
        answers: answers.value.map((a, i) => ({
          questionId: questions.value[i]?.questionId || i + 1,
          answer: a
        }))
      })
      const record = submitRes?.record || {}
      showResult.value = true
      result.value = {
        score: record.score || 0,
        correctCount: record.correctCount || 0,
        totalCount: record.totalCount || questions.value.length,
        aiFeedback: record.aiFeedback || ''
      }
      try {
        weakPoints.value = JSON.parse(record.weakPoints || '[]')
      } catch {
        weakPoints.value = []
      }

      const points = submitRes?.points || 0
      const slot = route.query.slot
      const moduleId = route.query.moduleId
      if (slot && moduleId) {
        planStore.setItemComplete(slot, moduleId, true)
      }
      ElMessage.success(points > 0 ? `提交成功，+${points} 积分` : '提交成功')
    } else {
      // 自由模式：通过 submitFreeListening 提交
      const res = await learningAPI.submitFreeListening({
        studentId: userStore.getUserId,
        materialId: currentMaterial.value?.id,
        questions: questions.value,
        answers: answerList,
        duration: Math.round(duration.value / 60) || 15
      })
      const evalData = res?.evaluation || res?.data?.evaluation || {}
      showResult.value = true
      result.value = {
        score: evalData.score || 0,
        correctCount: evalData.correctCount || 0,
        totalCount: evalData.totalCount || questions.value.length,
        aiFeedback: evalData.aiFeedback || ''
      }
      try {
        weakPoints.value = JSON.parse(evalData.weakPoints || '[]')
      } catch {
        weakPoints.value = []
      }

      const points = res?.points || res?.data?.points || 0
      ElMessage.success(points > 0 ? `提交成功，+${points} 积分` : '提交成功')
    }
    markTimelineTaskComplete()
  } catch (e) {
    console.error('提交失败:', e)
    ElMessage.error('提交失败')
  } finally {
    submitting.value = false
  }
}

function markTimelineTaskComplete() {
  const slot = route.query.slot
  const moduleId = route.query.moduleId
  if (slot && moduleId) planStore.setItemComplete(slot, moduleId, true)
}
</script>

<style scoped lang="scss">
.listening-page {
  padding: 48px 24px;
  background: var(--bg-page);
  min-height: calc(100vh - 56px);
  display: flex;
  align-items: center;
  justify-content: center;
}
.page-wrap {
  max-width: 720px;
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

// 选择区
.selection-section {
  border: 1px solid var(--border-light);
  padding: 40px 32px;
}
.filter-row {
  margin-bottom: 24px;
}
.form-select {
  width: 100%;
  padding: 12px 14px;
  font-size: 14px;
  color: var(--text-1);
  border: 1px solid var(--border-light);
  background: #fff;
  appearance: none;
  cursor: pointer;
  transition: var(--transition);
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='12' height='12' viewBox='0 0 12 12'%3E%3Cpath d='M3 4.5l3 3 3-3' fill='none' stroke='%23999' stroke-width='1.5'/%3E%3C/svg%3E");
  background-repeat: no-repeat;
  background-position: right 14px center;
  &:focus {
    outline: none;
    border-color: var(--text-1);
  }
}
.materials-list {
  display: flex;
  flex-direction: column;
  gap: 0;
}
.material-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 18px 0;
  border-bottom: 1px solid var(--border-light);
  cursor: pointer;
  transition: var(--transition);
  &:hover {
    padding-left: 8px;
  }
  &:last-child {
    border-bottom: none;
  }
  .item-title {
    font-size: 15px;
    color: var(--text-1);
  }
  .item-arrow {
    font-size: 14px;
    color: var(--text-3);
  }
}
.empty-hint {
  text-align: center;
  padding: 40px 0;
  font-size: 14px;
  color: var(--text-3);
}

// 训练区
.listening-content {
  border: 1px solid var(--border-light);
  padding: 40px 32px;
}

.content-head {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 32px;
  padding-bottom: 20px;
  border-bottom: 1px solid var(--border-light);
  .head-title {
    font-size: 15px;
    color: var(--text-1);
  }
}

// 播放器
.player-section {
  margin-bottom: 32px;
  padding-bottom: 28px;
  border-bottom: 1px solid var(--border-light);
}
.player-controls {
  display: flex;
  align-items: center;
  gap: 20px;
  margin-bottom: 16px;
}
.player-btn {
  flex-shrink: 0;
}
.player-progress {
  flex: 1;
}
.progress-bar {
  height: 4px;
  background: #eee;
  cursor: pointer;
  position: relative;
  margin-bottom: 8px;
  .progress-fill {
    height: 100%;
    background: var(--text-1);
    transition: width 0.1s linear;
  }
}
.time-display {
  font-size: var(--fs-small);
  color: var(--text-3);
  font-variant-numeric: tabular-nums;
}
.player-actions {
  display: flex;
  align-items: center;
  gap: 16px;
  .play-count {
    font-size: var(--fs-small);
    color: var(--text-3);
    font-variant-numeric: tabular-nums;
  }
}

// 题目生成中
.loading-questions {
  text-align: center;
  padding: 40px 0;
  .meeko-eyebrow {
    display: block;
    margin-bottom: 12px;
  }
  p {
    font-size: 14px;
    color: var(--text-3);
  }
}

// 选择题
.questions-section {
  margin-bottom: 24px;
  .meeko-eyebrow {
    display: block;
    margin-bottom: 8px;
  }
}
.questions-hint {
  font-size: 13px;
  color: var(--text-3);
  margin: 0 0 24px;
}

.question-item {
  margin-bottom: 28px;
  &:last-child {
    margin-bottom: 0;
  }
}
.q-stem {
  display: flex;
  gap: 10px;
  margin-bottom: 12px;
  font-size: 15px;
  color: var(--text-1);
  line-height: 1.6;
  .q-no {
    font-size: 13px;
    color: var(--text-3);
    font-weight: var(--fw-heavy);
    flex-shrink: 0;
    padding-top: 2px;
  }
}
.q-options {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding-left: 28px;
}

.option-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 14px;
  border: 1px solid var(--border-light);
  cursor: pointer;
  transition: var(--transition);
  &:hover {
    border-color: var(--text-3);
  }
  &.selected {
    border-color: var(--text-1);
    background: #f8f8f8;
  }
  .opt-letter {
    font-size: 13px;
    font-weight: var(--fw-heavy);
    color: var(--text-3);
    flex-shrink: 0;
    width: 18px;
  }
  .opt-text {
    font-size: 14px;
    color: var(--text-1);
    line-height: 1.5;
  }
}

// 结果
.result-section {
  text-align: center;
  padding: 8px 0 0;
  .meeko-eyebrow {
    display: block;
    margin-bottom: 16px;
  }
}
.result-score {
  margin-bottom: 8px;
  .score-num {
    font-size: 56px;
    font-weight: var(--fw-heavy);
    color: var(--text-1);
    letter-spacing: var(--tracking-h2);
    line-height: 1;
  }
  .score-label {
    font-size: 18px;
    color: var(--text-3);
  }
}
.result-meta {
  font-size: 14px;
  color: var(--text-3);
  margin-bottom: 20px;
}
.result-feedback {
  text-align: left;
  padding: 16px;
  border: 1px solid var(--border-light);
  margin-bottom: 20px;
  p {
    font-size: 14px;
    color: var(--text-1);
    line-height: 1.8;
    margin: 0;
  }
}
.result-weak {
  margin-bottom: 24px;
  .meeko-eyebrow {
    display: block;
    margin-bottom: 10px;
  }
  .weak-tags {
    display: flex;
    gap: 8px;
    flex-wrap: wrap;
    justify-content: center;
  }
}
.result-actions {
  display: flex;
  gap: 12px;
  justify-content: center;
}

// 操作按钮
.action-row {
  display: flex;
  align-items: center;
  gap: 16px;
  justify-content: center;
  padding-top: 20px;
  border-top: 1px solid var(--border-light);
}
.answered-hint {
  font-size: 13px;
  color: var(--text-3);
}
</style>
