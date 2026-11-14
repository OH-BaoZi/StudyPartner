<template>
  <LearningGuestPage
    v-if="!studentStore.isLoggedIn"
    eyebrow="WRONG QUESTION BOOK"
    title="错题本"
    description="错题自动留痕 · 同类题重练 · 越练越薄"
    login-title="登录后查看您的错题本"
    login-description="记录练习中的错题，通过复习与同类题重练巩固知识"
  />
  <div v-else class="wrong-questions-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">WRONG QUESTION BOOK</span>
        <h1>错题本</h1>
        <p>错题自动留痕 · 同类题重练 · 越练越薄</p>
      </div>

      <!-- 概览 + 操作 -->
      <section class="toolbar animate-fade-up">
        <div class="stats">
          <span class="stat-num">{{ unresolvedCount }}</span>
          <span class="stat-label">道未解决</span>
        </div>
        <div class="filters">
          <button
            v-for="f in STATUS_FILTERS"
            :key="f.value"
            class="filter-btn"
            :class="{ active: filterStatus === f.value }"
            @click="applyFilter(f.value)"
          >
            {{ f.label }}
          </button>
          <select v-model="filterKnowledge" class="knowledge-select" @change="loadList()">
            <option value="">全部知识点</option>
            <option v-for="k in knowledgeOptions" :key="k.id" :value="k.id">{{ k.name }}</option>
          </select>
        </div>
        <div class="actions">
          <button class="meeko-btn meeko-btn-ghost" @click="openManual">+ 手动录入</button>
          <button class="meeko-btn" @click="triggerPhoto">📷 拍照录题</button>
        </div>
      </section>

      <section v-if="savedQuestion" class="toolbar" role="status">
        <span>题目 #{{ savedQuestion.id }} 已保存，录入答案未经验证。</span>
        <button class="meeko-btn meeko-btn-ghost" @click="guideQuestion(savedQuestion)">引导讲解</button>
        <button class="meeko-btn" @click="startRepractice(savedQuestion)">同类题练习与批改</button>
        <router-link to="/learning/tasks">后续复习安排</router-link>
      </section>
      <div v-if="loading" class="loading-state animate-fade-up">加载中...</div>

      <div v-else-if="!list.length" class="empty-state animate-fade-up">
        <p>
          {{
            filterStatus === 'UNRESOLVED'
              ? '太棒了，暂无未解决错题！'
              : '还没有错题记录。做题答错会自动收录，也可以拍照录入。'
          }}
        </p>
        <router-link to="/learning/tasks" class="meeko-btn">去学习 →</router-link>
      </div>

      <!-- 错题列表 -->
      <section v-else class="wq-list">
        <div
          v-for="wq in list"
          :key="wq.id"
          class="wq-card animate-fade-up"
          :class="{ resolved: wq.status === 'RESOLVED' }"
        >
          <div class="wq-head" @click="toggleExpand(wq.id)">
            <span class="wq-index">#{{ wq.id }}</span>
            <span v-if="wq.knowledgeName" class="wq-knowledge">{{ wq.knowledgeName }}</span>
            <span class="wq-wrong-count" :class="{ hot: wq.wrongCount > 1 }"
              >错 {{ wq.wrongCount }} 次</span
            >
            <span class="wq-status" :class="wq.status === 'RESOLVED' ? 'ok' : 'pending'">
              {{ wq.status === 'RESOLVED' ? '✓ 已解决' : '未解决' }}
            </span>
            <span class="wq-source">{{ sourceLabel(wq.sourceType) }}</span>
          </div>
          <div class="wq-summary">
            <div class="wq-stem">{{ wq.stem }}</div>
            <div class="wq-actions" role="group" :aria-label="'题目 #' + wq.id + ' 的操作'">
              <button type="button" class="wq-action-btn primary" :disabled="guide.loading" @click="guideQuestion(wq)">引导讲解</button>
              <button
                type="button"
                class="wq-action-btn"
                :aria-expanded="expanded === wq.id"
                :aria-controls="'wrong-question-detail-' + wq.id"
                @click="toggleExpand(wq.id)"
              >{{ expanded === wq.id ? '收起' : '详情' }}</button>
              <button v-if="wq.status === 'UNRESOLVED' && (!isListening(wq) || wq.listeningTranscript?.trim())" type="button" class="wq-action-btn primary" @click="startRepractice(wq)">🔄 同类题重练</button>
              <button v-if="wq.status === 'UNRESOLVED'" type="button" class="wq-action-btn success" @click="resolveOne(wq)">标记已解决</button>
            </div>
          </div>

          <WrongQuestionListening
            v-if="isListening(wq)"
            :title="wq.materialTitle"
            :audio-url="wq.audioUrl"
            :transcript="wq.listeningTranscript"
            :active="playingQuestionId === wq.id"
            @play="playingQuestionId = wq.id"
          />

          <div v-if="expanded === wq.id" :id="'wrong-question-detail-' + wq.id" class="wq-detail">
            <div v-if="parseOptions(wq.options).length" class="wq-options">
              <div v-for="(opt, i) in parseOptions(wq.options)" :key="i" class="wq-option">
                {{ opt }}
              </div>
            </div>
            <div class="wq-answer-row">
              <span class="label">我的作答</span>
              <span class="value wrong">{{ wq.userAnswer || '—' }}</span>
            </div>
            <div class="wq-answer-row">
              <span class="label">{{ wq.sourceType === 'MANUAL' ? '录入答案（未经验证）' : '记录答案' }}</span>
              <span class="value right">{{ wq.correctAnswer || '—' }}</span>
            </div>
            <div v-if="wq.analysis" class="wq-analysis">{{ wq.analysis }}</div>
          </div>

          <div v-if="guide.id === wq.id" class="wq-analysis" role="status">{{ guide.loading ? '正在组织引导讲解…' : guide.content }}</div>
        </div>
      </section>
    </div>

    <!-- 重练弹窗 -->
    <div v-if="repractice.visible" class="modal-mask" @click.self="closeRepractice">
      <div class="modal">
        <h3>错题重练</h3>
        <div v-if="repractice.loading" class="modal-hint">AI 正在根据这道错题出变体题…</div>
        <template v-else-if="repractice.question">
          <div class="quiz-stem">{{ repractice.question.stem }}</div>
          <div v-if="quizOptions.length" class="quiz-options">
            <button
              v-for="opt in quizOptions"
              :key="opt"
              class="quiz-option"
              :class="{ picked: repractice.answer === optLetter(opt) }"
              @click="repractice.answer = optLetter(opt)"
            >
              {{ opt }}
            </button>
          </div>
          <div v-else class="quiz-input">
            <input v-model="repractice.answer" class="text-input" placeholder="输入你的答案…" />
          </div>

          <!-- 判分结果 -->
          <div
            v-if="repractice.result"
            class="quiz-result"
            :class="repractice.result.correct ? 'right' : 'wrong'"
          >
            <p class="result-head">
              {{
                repractice.result.correct
                  ? repractice.result.originalResolved ? '✓ 答对了！原错题已解决' : '✓ 同类题答对了，原错题仍保留待复习'
                  : '✗ 又错了，错题会继续留在本子里'
              }}
            </p>
            <p v-if="repractice.result.correctAnswer">标准答案：{{ repractice.result.correctAnswer }}</p>
            <RecommendationEvidence :evidence="repractice.result.recommendationEvidence" label="这次练习影响了什么" />
            <p>掌握度反映本知识点的练习表现，与六维画像、考试成绩分别记录。</p>
            <p v-if="reflectionMessage">{{ reflectionMessage }}</p>
            <router-link to="/plan/overview">查看并确认下一轮计划</router-link>
            <p v-if="repractice.result.analysis" class="result-analysis">
              {{ repractice.result.analysis }}
            </p>
            <p
              v-if="repractice.result.masteryDelta && repractice.result.masteryDelta.length"
              class="result-mastery"
            >
              {{ repractice.result.masteryDelta[0].knowledgeName || '知识点' }} 掌握度
              {{
                repractice.result.masteryDelta[0].before != null
                  ? repractice.result.masteryDelta[0].before + '%'
                  : '首次'
              }}
              → {{ repractice.result.masteryDelta[0].after }}%
            </p>
          </div>

          <div class="modal-actions repractice-actions">
            <button
              v-if="!repractice.result"
              class="meeko-btn"
              :disabled="!repractice.answer || repractice.submitting"
              @click="submitRepractice"
            >
              {{ repractice.submitting ? '正在提交…' : '提交答案' }}
            </button>
            <button v-else class="meeko-btn" @click="closeRepractice">完成</button>
            <button class="meeko-btn meeko-btn-ghost" @click="closeRepractice">取消</button>
            <button
              v-if="repractice.result"
              class="meeko-btn meeko-btn-ghost"
              :disabled="reflecting"
              @click="reflectLearning"
            >
              {{ reflecting ? '正在分析并审核…' : '根据最新练习审核学情' }}
            </button>
          </div>
        </template>
      </div>
    </div>

    <!-- 拍照录题 / 手动录入弹窗（共用表单） -->
    <div v-if="form.visible" class="modal-mask" @click.self="closeForm">
      <div class="modal form-modal">
        <h3>{{ form.photo ? '拍照录题' : '手动录入错题' }}</h3>
        <div v-if="form.photo" class="modal-hint">
          <input
            ref="photoInputRef"
            type="file"
            accept="image/jpeg,image/png"
            style="display: none"
            @change="onPhotoSelected"
          />
          <button class="meeko-btn" :disabled="form.recognizing" @click="photoInputRef?.click()">选择图片并识别</button>
          <p v-if="recognizeError" class="modal-hint" role="alert">{{ recognizeError }}，可重新选择图片或填写下方表单。</p>
          <p class="recognize-tip">仅支持 JPEG/PNG，最大5MB。识别结果需核对；未知字段留空，录入答案仅供参考。</p>
        </div>
        <div v-if="form.recognizing" class="modal-hint">AI 正在识别图片中的题目…</div>

        <template v-if="!form.photo || form.recognized">
          <div class="form-row">
            <label>题干 *</label>
            <textarea v-model="form.stem" rows="3" placeholder="题目原文"></textarea>
          </div>
          <div class="form-row">
            <label>选项（每行一个，可空）</label>
            <textarea
              v-model="form.optionsText"
              rows="3"
              placeholder="A. 选项一&#10;B. 选项二"
            ></textarea>
          </div>
          <div class="form-row two-col">
            <div>
              <label>我的作答</label>
              <input v-model="form.userAnswer" class="text-input" placeholder="当时错在哪" />
            </div>
            <div>
              <label>正确答案</label>
              <input v-model="form.correctAnswer" class="text-input" placeholder="标准答案" />
            </div>
          </div>
          <div class="form-row two-col">
            <div>
              <label>知识点</label>
              <input v-model="form.knowledgePoint" class="text-input" placeholder="如：虚拟语气" />
            </div>
            <div>
              <label>难度 (1-5)</label>
              <input
                v-model.number="form.difficulty"
                class="text-input"
                type="number"
                min="1"
                max="5"
              />
            </div>
          </div>
          <div class="form-row">
            <label>错因/解析（可空）</label>
            <textarea v-model="form.analysis" rows="2"></textarea>
          </div>
          <div class="modal-actions">
            <button class="meeko-btn" :disabled="saving || form.recognizing || !form.stem.trim()" @click="saveForm">{{ saving ? '正在保存…' : '确认并保存' }}</button>
            <button class="meeko-btn meeko-btn-ghost" @click="closeForm">取消</button>
          </div>
        </template>
      </div>
    </div>
  </div>
</template>

<script setup>
import LearningGuestPage from '@/components/learning/LearningGuestPage.vue'
import RecommendationEvidence from '@/components/learning/RecommendationEvidence.vue'
import WrongQuestionListening from '@/components/learning/WrongQuestionListening.vue'
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { wrongQuestionsAPI } from '@/api/modules/wrongQuestions'
import { planAPI } from '@/api/modules/plan'
import { useStudentStore } from '@/stores/modules/student'

const studentStore = useStudentStore()
const practiceStorageKey = () => 'wrong-practice:' + studentStore.getUserId

const reflecting = ref(false)
const reflectionMessage = ref('')
const reflectLearning = async () => {
  if (reflecting.value) return
  reflecting.value = true
  reflectionMessage.value = ''
  try {
    const result = await planAPI.reflect()
    reflectionMessage.value = result.message
  } catch {
    reflectionMessage.value = '审核请求失败，请稍后重试；请刷新学情页核对当前状态。'
  } finally {
    reflecting.value = false
  }
}


// ===== 列表与筛选 =====
const list = ref([])
const loading = ref(true)
const unresolvedCount = ref(0)
const filterStatus = ref('')
const filterKnowledge = ref('')
const expanded = ref(null)
const playingQuestionId = ref(null)
const isListening = (question) => question.practiceType === 'LISTENING'
  || !!(question.materialTitle || question.audioUrl || question.listeningTranscript)

const STATUS_FILTERS = [
  { value: '', label: '全部' },
  { value: 'UNRESOLVED', label: '未解决' },
  { value: 'RESOLVED', label: '已解决' }
]

const SOURCE_LABELS = {
  AGENT_EVAL: 'AI批改',
  TASK_SUBMIT: '任务',
  WORD_TRAIN: '单词训练',
  MANUAL: '手动录入',
  RE_PRACTICE: '同类题重练'
}
const sourceLabel = (s) => SOURCE_LABELS[s] || s

// 知识点筛选选项：{id, name} 对——后端按 knowledge_id 精确匹配，不能拿名称当 ID 传
const knowledgeOptions = computed(() => {
  const map = new Map()
  list.value.forEach((wq) => {
    if (wq.knowledgeId && wq.knowledgeName) {
      map.set(wq.knowledgeId, wq.knowledgeName)
    }
  })
  return Array.from(map, ([id, name]) => ({ id, name }))
})

const loadList = async () => {
  loading.value = true
  try {
    const params = { limit: 100 }
    if (filterStatus.value) params.status = filterStatus.value
    if (filterKnowledge.value) params.knowledgeId = filterKnowledge.value
    const data = await wrongQuestionsAPI.list(params)
    list.value = Array.isArray(data) ? data : []
    const count = await wrongQuestionsAPI.unresolvedCount()
    unresolvedCount.value = count?.count || 0
  } catch (e) {
    console.error('加载错题失败:', e)
  } finally {
    loading.value = false
  }
}
onMounted(async () => {
  if (!studentStore.isLoggedIn) return
  await loadList()
  await restoreRepractice()
})

const applyFilter = (value) => {
  filterStatus.value = value
  loadList()
}

const toggleExpand = (id) => {
  expanded.value = expanded.value === id ? null : id
}

const parseOptions = (options) => {
  if (!options) return []
  try {
    const arr = JSON.parse(options)
    return Array.isArray(arr) ? arr : []
  } catch {
    return options.split('\n').filter(Boolean)
  }
}

const resolveOne = async (wq) => {
  try {
    await wrongQuestionsAPI.resolve(wq.id)
    ElMessage.success('已标记解决')
    loadList()
  } catch (e) {
    console.error(e)
  }
}

// ===== 同类题重练 =====
const repractice = ref({
  visible: false,
  loading: false,
  question: null,
  answer: '',
  result: null,
  wrongQuestionId: null,
  practiceId: null,
  submitting: false
})

const quizOptions = computed(() => {
  const q = repractice.value.question
  if (!q) return []
  if (Array.isArray(q.options) && q.options.length) return q.options
  if (typeof q.options === 'string' && q.options.trim()) {
    try {
      const arr = JSON.parse(q.options)
      if (Array.isArray(arr)) return arr
    } catch {
      /* 逗号分隔兜底 */
    }
    return q.options.split('\n').filter(Boolean)
  }
  return []
})

const optLetter = (opt) =>
  String(opt)
    .match(/^\s*([A-Za-z])\b/)?.[1]
    ?.toUpperCase() || String(opt)

const startRepractice = async (wq) => {
  repractice.value = {
    visible: true,
    loading: true,
    question: null,
    answer: '',
    result: null,
    wrongQuestionId: wq.id,
    practiceId: null,
    submitting: false
  }
  try {
    const resp = await wrongQuestionsAPI.similar(wq.id)
    repractice.value.question = resp?.question || null
    repractice.value.practiceId = resp?.practiceId || null
    if (resp?.practiceId) {
      sessionStorage.setItem(practiceStorageKey(), JSON.stringify({
        wrongQuestionId: wq.id, practiceId: resp.practiceId
      }))
    }
    repractice.value.loading = false
    if (!repractice.value.question) {
      ElMessage.error('同类题生成失败，请稍后重试')
      closeRepractice()
    }
  } catch (e) {
    closeRepractice()
  }
}

const submitRepractice = async () => {
  const state = repractice.value
  if (!state.answer || !state.practiceId || state.submitting) return
  state.submitting = true
  try {
    const resp = await wrongQuestionsAPI.repractice(state.wrongQuestionId, {
      practiceId: state.practiceId,
      userAnswer: state.answer
    })
    state.result = {
      correct: !!resp?.correct,
      originalResolved: !!resp?.originalResolved,
      correctAnswer: resp?.correctAnswer,
      analysis: resp?.analysis,
      recommendationEvidence: resp?.recommendationEvidence,
      masteryDelta: resp?.masteryDelta || []
    }
    loadList()
  } catch (e) {
    ElMessage.error(e?.message || '提交失败，请重试')
  } finally {
    state.submitting = false
  }
}

const restoreRepractice = async () => {
  const saved = sessionStorage.getItem(practiceStorageKey())
  if (!saved) return
  try {
    const ids = JSON.parse(saved)
    const data = await wrongQuestionsAPI.practiceState(ids.wrongQuestionId, ids.practiceId)
    repractice.value = {
      visible: true, loading: false, question: data.question, answer: '',
      result: data.result || null, wrongQuestionId: data.wrongQuestionId,
      practiceId: data.practiceId, submitting: false
    }
  } catch {
    sessionStorage.removeItem(practiceStorageKey())
    ElMessage.warning('上次练习已失效或暂时无法读取，请重新开始重练')
  }
}

const closeRepractice = () => {
  sessionStorage.removeItem(practiceStorageKey())
  repractice.value = {
    visible: false,
    loading: false,
    question: null,
    answer: '',
    result: null,
    wrongQuestionId: null,
    practiceId: null,
    submitting: false
  }
}

// ===== 录入（拍照 / 手动共用表单） =====
const form = ref({
  visible: false,
  photo: false,
  recognized: false,
  recognizing: false,
  stem: '',
  optionsText: '',
  userAnswer: '',
  correctAnswer: '',
  knowledgePoint: '',
  difficulty: null,
  analysis: ''
})
const photoInputRef = ref(null)
const recognizeError = ref('')
const saving = ref(false)
const savedQuestion = ref(null)
const draftRequestId = ref(crypto.randomUUID())
const guide = ref({ id: null, loading: false, content: '' })
const guideQuestion = async (question) => {
  if (guide.value.loading) return
  guide.value = { id: question.id, loading: true, content: '' }
  try { guide.value.content = (await wrongQuestionsAPI.guide(question.id)).content }
  catch (error) { guide.value.content = error?.message || '讲解失败，请重试' }
  finally { guide.value.loading = false }
}

const openManual = () => {
  draftRequestId.value = crypto.randomUUID()
  recognizeError.value = ''
  form.value = {
    visible: true,
    photo: false,
    recognized: true,
    recognizing: false,
    stem: '',
    optionsText: '',
    userAnswer: '',
    correctAnswer: '',
    knowledgePoint: '',
    difficulty: null,
    analysis: ''
  }
}

const triggerPhoto = () => {
  draftRequestId.value = crypto.randomUUID()
  recognizeError.value = ''
  form.value = {
    visible: true,
    photo: true,
    recognized: false,
    recognizing: false,
    stem: '',
    optionsText: '',
    userAnswer: '',
    correctAnswer: '',
    knowledgePoint: '',
    difficulty: null,
    analysis: ''
  }
}

const onPhotoSelected = async (e) => {
  const file = e.target.files?.[0]
  e.target.value = ''
  if (!file) return
  if (!['image/jpeg', 'image/png'].includes(file.type) || file.size > 5 * 1024 * 1024) {
    recognizeError.value = '请选择5MB以内的 JPEG 或 PNG 图片'
    return
  }
  recognizeError.value = ''
  form.value.recognizing = true
  try {
    const fd = new FormData()
    fd.append('file', file)
    const draft = await wrongQuestionsAPI.recognize(fd)
    form.value.stem = draft?.stem || ''
    form.value.optionsText = Array.isArray(draft?.options)
      ? draft.options.join('\n')
      : draft?.options || ''
    form.value.correctAnswer =
      draft?.correctAnswer && draft.correctAnswer !== 'null' ? draft.correctAnswer : ''
    form.value.knowledgePoint =
      draft?.knowledgePoint && draft.knowledgePoint !== 'null' ? draft.knowledgePoint : ''
    form.value.difficulty = Number(draft?.difficulty) > 0 ? Number(draft.difficulty) : null
    form.value.analysis = draft?.analysis && draft.analysis !== 'null' ? draft.analysis : ''
    form.value.recognized = true
  } catch (err) {
    form.value.recognized = true
    recognizeError.value = err?.message || '图片识别失败'
    ElMessage.warning(recognizeError.value)
  } finally {
    form.value.recognizing = false
  }
}

const saveForm = async () => {
  if (saving.value || form.value.recognizing || !form.value.stem.trim()) return
  saving.value = true
  const f = form.value
  const options = f.optionsText.trim()
    ? f.optionsText
        .split('\n')
        .map((s) => s.trim())
        .filter(Boolean)
    : null
  try {
    const saved = await wrongQuestionsAPI.add({
      requestId: draftRequestId.value,
      sourceType: 'MANUAL',
      stem: f.stem,
      options,
      userAnswer: f.userAnswer,
      correctAnswer: f.correctAnswer,
      analysis: f.analysis,
      knowledgePoint: f.knowledgePoint,
      difficulty: f.difficulty === '' ? null : f.difficulty
    })
    savedQuestion.value = saved
    expanded.value = saved.id
    ElMessage.success('已保存，可继续引导讲解和同类题练习')
    form.value.visible = false
    loadList()
  } catch (e) {
    ElMessage.error(e?.message || '保存失败')
  } finally { saving.value = false }
}

const closeForm = () => {
  if (saving.value || form.value.recognizing) return
  form.value = {
    visible: false,
    photo: false,
    recognized: false,
    recognizing: false,
    stem: '',
    optionsText: '',
    userAnswer: '',
    correctAnswer: '',
    knowledgePoint: '',
    difficulty: null,
    analysis: ''
  }
}
</script>

<style scoped lang="scss">
.wrong-questions-page {
  padding-bottom: 80px;
}

/* ===== 工具栏 ===== */
.toolbar {
  display: flex;
  align-items: center;
  gap: 20px;
  flex-wrap: wrap;
  border: 1px solid var(--border-light);
  background: var(--bg-page);
  padding: 18px 22px;
  margin-bottom: 24px;
}

.stats {
  display: flex;
  align-items: baseline;
  gap: 6px;

  .stat-num {
    font-size: 34px;
    font-weight: 700;
    color: #c53537;
  }
  .stat-label {
    font-size: 12px;
    color: var(--text-3);
  }
}

.filters {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 1;
  flex-wrap: wrap;

  .filter-btn {
    padding: 6px 14px;
    border: 1px solid var(--border-light);
    background: var(--bg-page);
    font-size: 13px;
    color: var(--text-2);
    cursor: pointer;
    transition: var(--transition-fast);

    &.active {
      background: var(--text-1);
      color: #fff;
      border-color: var(--text-1);
      font-weight: 600;
    }
  }

  .knowledge-select {
    padding: 6px 10px;
    border: 1px solid var(--border-light);
    background: var(--bg-page);
    font-size: 13px;
    color: var(--text-1);
    outline: none;
  }
}

.actions {
  display: flex;
  gap: 10px;
}

/* ===== 列表 ===== */
.wq-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.wq-card {
  border: 1px solid var(--border-light);
  background: var(--bg-page);
  padding: 16px 20px;
  transition: var(--transition-fast);

  &.resolved {
    opacity: 0.62;
  }
}

.wq-head {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 8px;
  cursor: pointer;

  .wq-index {
    font-size: 12px;
    color: var(--text-4, #bbb);
  }
  .wq-knowledge {
    font-size: 12px;
    font-weight: 600;
    color: #2b6de5;
    background: rgba(43, 109, 229, 0.08);
    padding: 2px 8px;
    border-radius: 4px;
  }
  .wq-wrong-count {
    font-size: 12px;
    color: var(--text-2);
    &.hot {
      color: #c53537;
      font-weight: 700;
    }
  }
  .wq-status {
    font-size: 12px;
    padding: 1px 8px;
    border-radius: 10px;
    &.pending {
      color: #b45309;
      background: rgba(240, 122, 0, 0.1);
    }
    &.ok {
      color: #177a4c;
      background: rgba(34, 160, 107, 0.12);
    }
  }
  .wq-source {
    margin-left: auto;
    font-size: 11px;
    color: var(--text-4, #bbb);
  }
}

.wq-summary {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  gap: 24px;
}

.wq-stem {
  min-width: 0;
  font-size: 14px;
  line-height: 1.6;
  color: var(--text-1);
  white-space: pre-wrap;
  word-break: break-word;
}

.wq-detail {
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px dashed var(--border-light);

  .wq-options {
    display: flex;
    flex-direction: column;
    gap: 4px;
    margin-bottom: 10px;

    .wq-option {
      font-size: 13px;
      color: var(--text-2);
    }
  }

  .wq-answer-row {
    display: flex;
    gap: 10px;
    font-size: 13px;
    padding: 3px 0;

    .label {
      color: var(--text-3);
      min-width: 64px;
    }
    .value.wrong {
      color: #c53537;
    }
    .value.right {
      color: #177a4c;
    }
  }

  .wq-analysis {
    margin-top: 8px;
    font-size: 12px;
    color: var(--text-2);
    line-height: 1.7;
    background: var(--bg-soft);
    padding: 8px 12px;
    border-radius: 4px;
    white-space: pre-wrap;
  }
}

.wq-actions {
  display: flex;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 8px;

  .wq-action-btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    min-height: 34px;
    padding: 7px 12px;
    border: 1px solid #dce1e7;
    border-radius: 6px;
    background: #fff;
    font-family: inherit;
    font-size: 13px;
    line-height: 1.4;
    white-space: nowrap;
    color: var(--text-2);
    cursor: pointer;
    transition: var(--transition-fast);

    &:hover {
      background: #f3f4f6;
      border-color: #b8c0cc;
    }

    &:focus-visible {
      outline: 2px solid #2b6de5;
      outline-offset: 2px;
    }

    &.primary {
      color: #1d4ed8;
      background: #eff6ff;
      border-color: #bfdbfe;

      &:hover {
        background: #dbeafe;
        border-color: #93c5fd;
      }
    }

    &.success {
      color: #15803d;
      background: #f0fdf4;
      border-color: #bbf7d0;

      &:hover {
        background: #dcfce7;
        border-color: #86efac;
      }
    }

    &:disabled {
      opacity: 0.5;
      cursor: wait;
    }
  }
}

@media (max-width: 900px) {
  .wq-summary {
    grid-template-columns: minmax(0, 1fr);
    gap: 14px;
  }
}

@media (max-width: 600px) {
  .wq-actions {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));

    .wq-action-btn {
      padding: 7px 8px;
      font-size: 12px;
    }
  }
}

/* ===== 弹窗 ===== */
.modal-mask {
  position: fixed;
  inset: 0;
  background: rgba(20, 24, 34, 0.45);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 100;
  padding: 24px;
}

.modal {
  background: #fff;
  width: 560px;
  max-width: 100%;
  max-height: 86vh;
  overflow-y: auto;
  padding: 26px 28px;
  border-radius: 6px;

  h3 {
    margin: 0 0 14px;
    font-size: 18px;
  }
}

.modal-hint {
  color: var(--text-2);
  font-size: 14px;
  padding: 10px 0;
}

.recognize-tip {
  font-size: 12px;
  color: var(--text-3);
  margin-top: 8px;
}

.quiz-stem {
  font-size: 15px;
  line-height: 1.7;
  color: var(--text-1);
  margin-bottom: 14px;
  white-space: pre-wrap;
}

.quiz-options {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 14px;

  .quiz-option {
    text-align: left;
    padding: 10px 14px;
    border: 1px solid var(--border-light);
    background: var(--bg-page);
    font-size: 14px;
    color: var(--text-1);
    cursor: pointer;
    transition: var(--transition-fast);

    &:hover {
      border-color: var(--text-1);
    }
    &.picked {
      border-color: #2b6de5;
      background: rgba(43, 109, 229, 0.06);
      font-weight: 600;
    }
  }
}

.quiz-input {
  margin-bottom: 14px;
  .text-input {
    width: 100%;
    padding: 10px 12px;
    border: 1px solid var(--border-light);
    font-size: 14px;
    outline: none;
  }
}

.quiz-result {
  padding: 12px 14px;
  border-radius: 4px;
  margin-bottom: 14px;
  font-size: 13px;

  &.right {
    background: rgba(34, 160, 107, 0.08);
    border: 1px solid rgba(34, 160, 107, 0.3);
  }
  &.wrong {
    background: rgba(229, 72, 77, 0.06);
    border: 1px solid rgba(229, 72, 77, 0.3);
  }

  .result-head {
    margin: 0 0 6px;
    font-weight: 700;
  }
  .result-analysis {
    margin: 0 0 6px;
    color: var(--text-2);
    line-height: 1.6;
    white-space: pre-wrap;
  }
  .result-mastery {
    margin: 0;
    color: var(--text-2);
    font-weight: 600;
  }
}

.modal-actions {
  display: flex;
  gap: 12px;
  margin-top: 10px;
}

.repractice-actions {
  flex-wrap: wrap;
}

/* ===== 表单 ===== */
.form-modal {
  width: 620px;
}

.form-row {
  margin-bottom: 14px;

  label {
    display: block;
    font-size: 12px;
    color: var(--text-3);
    margin-bottom: 5px;
  }

  textarea,
  .text-input {
    width: 100%;
    padding: 9px 12px;
    border: 1px solid var(--border-light);
    font-size: 13px;
    font-family: inherit;
    color: var(--text-1);
    outline: none;
    box-sizing: border-box;
    resize: vertical;

    &:focus {
      border-color: var(--text-1);
    }
  }

  &.two-col {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 14px;
  }
}

.loading-state,
.empty-state {
  text-align: center;
  padding: 60px 0;
  color: var(--text-3);

  p {
    margin-bottom: 18px;
  }
}
</style>
