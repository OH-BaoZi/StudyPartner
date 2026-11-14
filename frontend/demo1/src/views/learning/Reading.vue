<template>
  <div class="reading-page tasks-page" :class="{ 'has-result': showResult }">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">READING</span>
        <h1>阅读理解</h1>
        <p>{{ modeLabel }} · AI 生成对应阅读材料与题目</p>
      </div>

      <div
        class="reading-content animate-fade-up"
        v-if="!loading && !loadError && article.text && questions.length && !showResult"
      >
        <section class="article-section">
          <span class="meeko-eyebrow">ARTICLE</span>
          <h2 class="article-title">{{ article.title }}</h2>
          <p class="article-text">{{ article.text }}</p>
        </section>

        <section class="questions-section">
          <span class="meeko-eyebrow">QUESTIONS</span>
          <p class="questions-hint">阅读材料后，选择每道题的正确答案</p>
          <div v-for="(q, idx) in questions" :key="q.questionId || idx" class="question-item">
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
                <span class="opt-text">{{ opt.replace(/^[A-Z]\.\s*/, '') }}</span>
              </label>
            </div>
          </div>
        </section>

        <div class="action-row">
          <button class="meeko-btn" @click="submitAnswers" :disabled="submitting || !allAnswered">
            {{ submitting ? '提交中...' : '提交答案 →' }}
          </button>
          <span class="answered-hint" v-if="!allAnswered">
            已答 {{ answeredCount }} / {{ questions.length }} 题
          </span>
        </div>
      </div>

      <div v-if="!loading && !showResult && (loadError || !article.text || !questions.length)" role="alert">
        <p>{{ loadError || '阅读材料或题目不完整，请重试。' }}</p>
        <button class="meeko-btn" @click="retryLoading">
          {{ route.query.taskId ? '重试加载' : '重新生成' }}
        </button>
      </div>
      <TaskGenerating
        v-if="loading"
        class="loading-section animate-fade-up"
        title="AI 正在生成阅读材料与题目"
      />

      <div class="result-section animate-fade-up" v-if="showResult">
        <span class="meeko-eyebrow">RESULT</span>
        <div class="result-score">
          <span class="score-num">{{ result.score }}</span>
          <span class="score-label">/ 100</span>
        </div>
        <div class="result-meta">正确 {{ result.correctCount }} / {{ result.totalCount }} 题</div>
        <PracticeFeedback :details="result.details || []" :questions="questions" />
        <div class="result-feedback" v-if="result.aiFeedback">
          <p>{{ result.aiFeedback }}</p>
        </div>
        <div class="result-actions">
          <button v-if="!route.query.taskId" class="meeko-btn" @click="retryQuestions">再做一次</button>
          <button class="meeko-btn btn-outline" @click="$router.push('/learning/tasks')">
            返回学习中心
          </button>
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
import PracticeFeedback from '@/components/learning/PracticeFeedback.vue'
import TaskGenerating from '@/components/learning/TaskGenerating.vue'
import { useStudyTimer } from '@/composables/useStudyTimer'
import { ElMessage } from 'element-plus'
import { resolveLearningMode, learningModeLabel } from '@/utils/learningTaskMode'

const studyTime = useStudyTimer()
const route = useRoute()
const userStore = useStudentStore()
const planStore = usePlanStore()
const taskName = String(route.query.taskName || '英语阅读理解')
const taskMode = resolveLearningMode('READING', taskName)
const modeLabel = learningModeLabel(taskMode)

const loading = ref(true)
const loadError = ref('')
const submitting = ref(false)
const article = ref({ title: '', text: '' })
const practiceId = ref('')
const questions = ref([])
const answers = ref([])
const showResult = ref(false)
const result = ref({})

const answeredCount = computed(() => answers.value.filter((a) => a !== null && a !== '').length)
const allAnswered = computed(
  () => questions.value.length > 0 && answeredCount.value === questions.value.length
)

function extractLetter(opt) {
  if (!opt) return ''
  const m = opt.match(/^([A-Z])/)
  return m ? m[1] : ''
}

onMounted(async () => {
  const taskId = route.query.taskId
  if (taskId) {
    await loadTaskData(taskId)
  } else {
    await generateFreeReading()
  }
})

async function loadTaskData(taskId) {
  loading.value = true
  loadError.value = ''
  try {
    const result = await learningAPI.startTask({
      studentId: userStore.getUserId,
      taskId: Number(taskId)
    }, { skipErrorMessage: true, timeout: 270000 })
    applyReadingData(result?.material, result?.questions, result?.practiceId)
  } catch (e) {
    console.error('加载任务失败:', e)
    loadError.value = e.response?.data?.message || e.message || '阅读任务加载失败，请重试。'
  } finally {
    loading.value = false
  }
}

async function generateFreeReading() {
  loading.value = true
  loadError.value = ''
  try {
    const qRes = await learningAPI.generateReadingQuestions({
      title: taskName,
      taskName,
      content: '',
      studentId: userStore.getUserId
    }, { skipErrorMessage: true, timeout: 270000 })
    applyReadingData({ title: taskName, content: qRes?.passage }, qRes?.questions, qRes?.practiceId)
  } catch (e) {
    console.error('生成题目失败:', e)
    loadError.value = e.response?.data?.message || e.message || '阅读题目生成失败，请重试。'
  } finally {
    loading.value = false
  }
}

function applyReadingData(material, nextQuestions, id) {
  const text = material?.content || material?.text || ''
  if (!text.trim() || !Array.isArray(nextQuestions) || !nextQuestions.length || !id) {
    throw new Error('阅读材料或题目不完整，请重试。')
  }
  article.value = { title: material?.title || '阅读理解', text }
  practiceId.value = id
  questions.value = nextQuestions
  answers.value = new Array(nextQuestions.length).fill(null)
}

function retryLoading() {
  if (loading.value) return
  return route.query.taskId ? loadTaskData(route.query.taskId) : generateFreeReading()
}

async function submitAnswers() {
  if (submitting.value || !allAnswered.value) return
  submitting.value = true
  try {
    const taskId = route.query.taskId
    const answerList = answers.value.map((a) => extractLetter(a))

    if (taskId) {
      const submitRes = await learningAPI.submitTask({
        studentId: userStore.getUserId,
        taskId: Number(taskId),
        practiceId: practiceId.value,
        duration: studyTime.minutes(),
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
        aiFeedback: record.aiFeedback || '',
        details: submitRes.evaluation?.details || []
      }
      const points = submitRes?.points || 0
      const slot = route.query.slot
      const moduleId = route.query.moduleId
      if (slot && moduleId) {
        planStore.setItemComplete(slot, moduleId, true)
      }
      ElMessage.success(points > 0 ? `提交成功，+${points} 积分` : '提交成功')
    } else {
      const res = await learningAPI.submitFreeReading({
        studentId: userStore.getUserId,
        practiceId: practiceId.value,
        answers: answerList
      })
      const evalData = res?.evaluation || res?.data?.evaluation || {}
      showResult.value = true
      result.value = {
        score: evalData.score || 0,
        correctCount: evalData.correctCount || 0,
        totalCount: evalData.totalCount || questions.value.length,
        details: evalData.details || [],
        aiFeedback: evalData.aiFeedback || ''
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

function retryQuestions() {
  if (!route.query.taskId) {
    showResult.value = false
    result.value = {}
    generateFreeReading()
    return
  }
  showResult.value = false
  result.value = {}
  answers.value = new Array(questions.value.length).fill(null)
}
</script>

<style scoped lang="scss">
.reading-page {
  padding: 48px 24px;
  background: var(--bg-page);
  min-height: calc(100vh - 56px);
  display: flex;
  align-items: center;
  justify-content: center;
}
.page-wrap {
  max-width: 860px;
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

.reading-content {
  border: 1px solid var(--border-light);
  padding: 48px 40px;
}

.article-section {
  margin-bottom: 48px;
  padding-bottom: 32px;
  border-bottom: 1px solid var(--border-light);
  .meeko-eyebrow {
    display: block;
    margin-bottom: 16px;
  }
  .article-title {
    font-size: var(--fs-h3);
    color: var(--text-1);
    margin: 0 0 20px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
    line-height: 1.3;
  }
  .article-text {
    font-size: 15px;
    color: var(--text-2);
    line-height: 1.9;
    margin: 0;
    white-space: pre-wrap;
  }
}

.questions-section {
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

.action-row {
  display: flex;
  align-items: center;
  gap: 16px;
  justify-content: center;
  padding-top: 28px;
  margin-top: 8px;
  border-top: 1px solid var(--border-light);
}
.answered-hint {
  font-size: 13px;
  color: var(--text-3);
}

.loading-section {
  border: 1px solid var(--border-light);
}

.result-section {
  text-align: center;
  padding: 40px;
  border: 1px solid var(--border-light);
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
.result-actions {
  display: flex;
  gap: 12px;
  justify-content: center;
}

@media (max-width: 600px) {
  .reading-page.has-result {
    padding: 24px 12px;

    .page-wrap { padding: 0; }
    .result-section { padding: 24px 12px; }
    .result-actions { flex-wrap: wrap; }
  }
}
</style>
