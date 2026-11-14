<template>
  <div class="grammar-page tasks-page" :class="{ 'has-result': showResult }">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">GRAMMAR</span>
        <h1>语法专项训练</h1>
        <p>{{ modeLabel }} · AI 根据学情生成对应专项题目</p>
      </div>

      <!-- 选择题 -->
      <div class="grammar-content animate-fade-up" v-if="questions.length && !showResult">
        <span class="meeko-eyebrow">QUESTIONS</span>
        <p class="questions-hint">选择每道语法题的正确答案</p>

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
              <span class="opt-text">{{ opt.replace(/^[A-D]\.\s*/, '') }}</span>
            </label>
          </div>
        </div>

        <div class="action-row">
          <button class="meeko-btn" @click="submitAnswers" :disabled="submitting || !allAnswered">
            {{ submitting ? '提交中...' : '提交答案 →' }}
          </button>
          <span class="answered-hint" v-if="!allAnswered">
            已答 {{ answeredCount }} / {{ questions.length }} 题
          </span>
        </div>
      </div>

      <!-- 加载中 -->
      <TaskGenerating
        v-else-if="loading"
        class="loading-section animate-fade-up"
        title="AI 正在生成语法题目"
      />

      <div v-else-if="loadError" class="load-error" role="alert">
        <p>{{ loadError }}</p>
        <button class="meeko-btn" @click="retryLoading">重新加载</button>
        <button class="meeko-btn btn-outline" @click="$router.push('/learning/tasks')">
          返回学习中心
        </button>
      </div>

      <!-- 结果 -->
      <div class="result-section animate-fade-up" v-if="showResult">
        <span class="meeko-eyebrow">RESULT</span>
        <div class="result-score">
          <span class="score-num">{{ result.score }}</span>
          <span class="score-label">/ 100</span>
        </div>
        <div class="result-meta">正确 {{ result.correctCount }} / {{ result.totalCount }} 题</div>
        <PracticeFeedback :details="result.details || []" :questions="questions" />
        <p v-if="!result.details?.length" class="result-feedback">该学习记录未保存逐题反馈，可查看本次成绩与学习建议。</p>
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
const taskName = String(route.query.taskName || '英语语法综合练习')
const taskMode = resolveLearningMode('GRAMMAR', taskName)
const modeLabel = learningModeLabel(taskMode)

const loading = ref(true)
const loadError = ref('')
const submitting = ref(false)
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
  const m = opt.match(/^([A-D])/)
  return m ? m[1] : ''
}

onMounted(async () => {
  const taskId = route.query.taskId
  if (taskId) {
    await loadTaskData(taskId)
  } else {
    await generateQuestions()
  }
})

async function loadTaskData(taskId) {
  loading.value = true
  loadError.value = ''
  try {
    const completed = await learningAPI.getTaskResult(Number(taskId))
    if (completed) {
      questions.value = completed.questions || []
      displayResult(completed)
      return
    }
    let task
    try {
      task = await learningAPI.startTask({
        studentId: userStore.getUserId,
        taskId: Number(taskId)
      }, { skipErrorMessage: true })
    } catch (error) {
      if (error.status !== 409 && error.response?.status !== 409) throw error
      // 另一个标签页可能在读取状态后完成任务；回看保存结果，不重新发题。
      const saved = await learningAPI.getTaskResult(Number(taskId))
      if (!saved) throw error
      questions.value = saved.questions || []
      displayResult(saved)
      return
    }
    if (!task?.questions?.length || !task.practiceId) {
      throw new Error('任务题目暂不可用，请重新加载')
    }
    practiceId.value = task.practiceId
    questions.value = task.questions
    answers.value = new Array(task.questions.length).fill(null)
  } catch (e) {
    console.error('加载任务失败:', e)
    loadError.value = e.message || '任务加载失败，请重试'
  } finally {
    loading.value = false
  }
}

async function generateQuestions() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await learningAPI.generateGrammarQuestions({
      topic: taskName,
      taskName,
      studentId: userStore.getUserId
    })
    practiceId.value = res.practiceId
    const qs = res?.questions || res?.data?.questions || []
    questions.value = qs
    answers.value = new Array(qs.length).fill(null)
  } catch (e) {
    console.error('生成题目失败:', e)
    loadError.value = e.message || '题目生成失败，请重试'
  } finally {
    loading.value = false
  }
}

function retryLoading() {
  return route.query.taskId ? loadTaskData(route.query.taskId) : generateQuestions()
}

function displayResult(saved) {
  const record = saved.record || saved.evaluation || {}
  result.value = {
    score: record.score ?? 0,
    correctCount: record.correctCount ?? 0,
    totalCount: record.totalCount ?? questions.value.length,
    aiFeedback: record.aiFeedback || '',
    details: saved.evaluation?.details || []
  }
  showResult.value = true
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
      displayResult(submitRes)
      const points = submitRes?.points || 0
      ElMessage.success(points > 0 ? `提交成功，+${points} 积分` : '提交成功')
    } else {
      const res = await learningAPI.submitFreeGrammar({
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
    generateQuestions()
    return
  }
  showResult.value = false
  result.value = {}
  answers.value = new Array(questions.value.length).fill(null)
}
</script>

<style scoped lang="scss">
.grammar-page {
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

.grammar-content {
  border: 1px solid var(--border-light);
  padding: 40px 32px;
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

.load-error {
  padding: 32px 16px;
  text-align: center;

  p { margin-bottom: 20px; }
  button { margin: 6px; }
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
  .grammar-page.has-result {
    padding: 24px 12px;

    .page-wrap { padding: 0; }
    .result-section { padding: 24px 12px; }
    .result-actions { flex-wrap: wrap; }
  }
}
</style>
