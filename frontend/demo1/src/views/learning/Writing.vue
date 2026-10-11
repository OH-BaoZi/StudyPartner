<!-- e:\CodeLearning\伴学助手\StudyAgent\frontend\demo1\src\views\learning\Writing.vue -->
<template>
  <div class="writing-page tasks-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">WRITING</span>
        <h1>写作训练</h1>
        <p>查看题目要求,撰写或上传作文,AI 评估完成度</p>
      </div>

      <div class="writing-grid">
        <section class="task-panel animate-fade-up">
          <span class="meeko-eyebrow">TASK</span>
          <h2 class="section-h2">{{ currentTask.title }}</h2>
          <p class="task-detail">{{ currentTask.detail }}</p>
          <div class="task-req">
            <span class="meeko-eyebrow">REQUIREMENTS</span>
            <ul>
              <li v-for="(r, i) in currentTask.requirements" :key="i">{{ r }}</li>
            </ul>
          </div>
          <button class="meeko-btn regen-btn" :disabled="topicLoading" @click="generateTopic">
            {{ topicLoading ? 'AI 出题中...' : '↻ 换一题' }}
          </button>
        </section>

        <section class="submit-panel animate-fade-up" style="animation-delay: 0.1s">
          <span class="meeko-eyebrow">SUBMIT</span>
          <h3 class="panel-h3">在线撰写</h3>
          <el-input
            v-model="essayText"
            type="textarea"
            :rows="10"
            :placeholder="inputPlaceholder"
            class="essay-input"
          />

          <div class="upload-area">
            <span class="meeko-eyebrow">UPLOAD</span>
            <el-upload
              :auto-upload="false"
              :on-change="onFileChange"
              :on-remove="onFileRemove"
              :limit="1"
              accept=".doc,.docx,.pdf,.txt,.jpg,.jpeg,.png"
            >
              <a class="meeko-link">点击上传文件 →</a>
            </el-upload>
          </div>

          <button
            class="meeko-btn submit-btn"
            :disabled="submitting || (!essayText && !uploadFile)"
            @click="submitEssay"
          >
            {{ submitting ? 'AI 评估中...' : '提交 AI 评估 →' }}
          </button>
        </section>
      </div>

      <section v-if="result" class="result-panel animate-fade-up">
        <span class="meeko-eyebrow">AI FEEDBACK</span>
        <h3 class="panel-h3">评估结果</h3>

        <div class="result-stats">
          <div class="stat">
            <span class="stat-label">完成度</span>
            <span class="stat-value">{{ result.completionRate }}%</span>
          </div>
          <div class="stat">
            <span class="stat-label">得分</span>
            <span class="stat-value">{{ result.score }}/100</span>
          </div>
          <div class="stat">
            <span class="stat-label">状态</span>
            <span class="stat-value" :class="{ 'stat-pass': result.completed }">
              {{ result.completed ? '已达到完成标准' : '未达到完成标准' }}
            </span>
          </div>
        </div>

        <div class="result-feedback">
          <span class="meeko-eyebrow">FEEDBACK</span>
          <p>{{ result.feedback }}</p>
        </div>

        <div class="result-actions">
          <button v-if="result.completed" class="meeko-btn" @click="confirmDone">确认完成 →</button>
          <button class="meeko-link redo-btn" @click="resetSubmission">重新提交</button>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { usePlanStore } from '@/stores/modules/plan'
import { planAPI } from '@/api/modules/plan'
import { learningAPI } from '@/api/modules/learning'
import { useStudentStore } from '@/stores/modules/student'

const route = useRoute()
const router = useRouter()
const planStore = usePlanStore()
const studentStore = useStudentStore()

// 写作题目：进入页面时由 AI 结合学情 + 考试类型生成，失败则回退到默认题
const defaultTask = {
  title: route.query.taskName || '雅思小作文 Task 1',
  detail: '请根据以下图表描述数据变化趋势,字数不少于 150 字。',
  requirements: ['至少 150 字', '包含总体趋势概述', '使用具体数据支撑', '语法正确,用词多样']
}
const currentTask = ref({
  title: 'AI 生成中...',
  detail: '正在结合你的学情与考试类型生成作文题目，请稍候。',
  requirements: []
})
const topicLoading = ref(true)
const taskMode = ref('FULL_ESSAY')

const resolveMode = (name) => {
  const value = name || ''
  if (value.includes('句式') || value.includes('升级')) return 'SENTENCE_UPGRADE'
  if (value.includes('范文') || value.includes('精读')) return 'MODEL_READING'
  if (value.includes('小作文') || value.includes('Task 1') || value.includes('图表')) return 'SMALL_ESSAY'
  return 'FULL_ESSAY'
}

const inputPlaceholder = computed(() => {
  if (taskMode.value === 'SENTENCE_UPGRADE') return '逐条改写题目中的句子，保留原意并提升表达'
  if (taskMode.value === 'MODEL_READING') return '填写范文结构、好句摘录和问题分析，不需要另写作文'
  return '在此输入你的作文,或上传 doc/pdf/txt 文件'
})

const localTaskForMode = (mode) => {
  if (mode === 'SENTENCE_UPGRADE') {
    return {
      title: route.query.taskName || '句式升级训练',
      detail: '请逐条改写以下 5 个英文句子,在保留原意的前提下提升表达。原句:\n1. The book is very useful for students.\n2. Because it was raining, we stayed at home.\n3. I think learning English is important.\n4. He finished his homework and he went to bed.\n5. This is a problem that many people care about.',
      requirements: ['每题写出一个升级后的完整句子', '至少使用 2 种从句、非谓语或连接词结构', '保留原句含义,注意语法和标点']
    }
  }
  if (mode === 'MODEL_READING') {
    return {
      title: route.query.taskName || '范文精读训练',
      detail: '阅读给出的英语范文,完成结构拆解、好句摘录和问题分析,不需要另写作文。',
      requirements: ['标出开头、主体和结尾结构', '摘录 3 个值得学习的句式', '用中文说明文章的组织方式']
    }
  }
  if (mode === 'SMALL_ESSAY') return { ...defaultTask }
  return {
    title: route.query.taskName || '英语写作训练',
    detail: '请完成一篇 150-250 词的英语议论文或说明文,明确观点并提供理由。',
    requirements: ['完成 150-250 词', '结构包含引言、主体和结尾', '使用具体理由或例子支撑观点']
  }
}

const isInvalidTopicForMode = (data, mode) => {
  if (!data || !data.title || !data.detail) return true
  if (mode !== 'SENTENCE_UPGRADE') return false
  const text = `${data.title} ${data.detail} ${(data.requirements || []).join(' ')}`.toLowerCase()
  return ['写一篇', '作文', '短文', 'essay', 'paragraph', 'write a', '字数', '词数', 'words'].some((word) => text.includes(word))
}

// AI 生成写作题目（结合学情 + 考试类型）
const generateTopic = async () => {
  topicLoading.value = true
  try {
    taskMode.value = resolveMode(route.query.taskName)
    const data = await learningAPI.generateWritingTopic(
      studentStore.getUserId || undefined,
      route.query.taskName || ''
    )
    if (data && data.success && data.title && !isInvalidTopicForMode(data, taskMode.value)) {
      // The mode is defined by the plan/task name. Never let an LLM response downgrade it.
      currentTask.value = {
        title: data.title,
        detail: data.detail || '',
        requirements: Array.isArray(data.requirements) ? data.requirements : []
      }
    } else {
      currentTask.value = localTaskForMode(taskMode.value)
    }
  } catch (e) {
    console.error('AI 出题失败:', e)
    currentTask.value = localTaskForMode(taskMode.value)
  } finally {
    topicLoading.value = false
  }
}

onMounted(generateTopic)

const essayText = ref('')
const uploadFile = ref(null)
const submitting = ref(false)
const result = ref(null)

const onFileChange = (file) => {
  uploadFile.value = file.raw
}
const onFileRemove = () => {
  uploadFile.value = null
}

const submitEssay = async () => {
  if (!essayText.value && !uploadFile.value) {
    ElMessage.warning('请输入作文或上传文件')
    return
  }
  submitting.value = true
  result.value = null
  try {
    if (uploadFile.value) {
      const formData = new FormData()
      formData.append('file', uploadFile.value)
      formData.append('taskName', currentTask.value.title)
      formData.append('taskType', 'WRITING')
      formData.append(
        'taskDetail',
        `任务模式：${taskMode.value}。${currentTask.value.detail} ` +
          currentTask.value.requirements.join(';')
      )
      const data = await planAPI.verifySubmission(formData)
      result.value = data
    } else {
      const blob = new Blob([essayText.value], { type: 'text/plain' })
      const file = new File([blob], 'essay.txt', { type: 'text/plain' })
      const formData = new FormData()
      formData.append('file', file)
      formData.append('taskName', currentTask.value.title)
      formData.append('taskType', 'WRITING')
      formData.append(
        'taskDetail',
        `任务模式：${taskMode.value}。${currentTask.value.detail} ` +
          currentTask.value.requirements.join(';')
      )
      const data = await planAPI.verifySubmission(formData)
      result.value = data
    }
  } catch (e) {
    console.error(e)
    ElMessage.error('AI 评估失败: ' + (e.message || '未知错误'))
  } finally {
    submitting.value = false
  }
}

const resetSubmission = () => {
  result.value = null
  essayText.value = ''
  uploadFile.value = null
}

const confirmDone = () => {
  const slot = route.query.slot
  const moduleId = route.query.moduleId
  if (slot && moduleId) {
    planStore.setItemComplete(slot, moduleId, true)
  }
  ElMessage.success('已确认完成')
  router.push('/learning/tasks')
}
</script>

<style scoped lang="scss">
.writing-page {
  padding: 48px 24px;
  background: var(--bg-page);
  min-height: calc(100vh - 56px);
  display: flex;
  align-items: center;
  justify-content: center;
}
.page-wrap {
  max-width: 1000px;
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

.writing-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 48px;
  margin-bottom: 48px;
}
@media (max-width: 768px) {
  .writing-grid {
    grid-template-columns: 1fr;
    gap: 32px;
  }
}

.task-panel,
.submit-panel {
  .meeko-eyebrow {
    display: block;
    margin-bottom: 14px;
  }
  .section-h2 {
    font-size: var(--fs-h3);
    color: var(--text-1);
    margin: 0 0 16px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
  }
  .panel-h3 {
    font-size: 18px;
    color: var(--text-1);
    margin: 0 0 20px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
  }
}

.task-detail {
  font-size: 15px;
  color: var(--text-2);
  line-height: 1.8;
  margin: 0 0 32px;
  padding-bottom: 24px;
  border-bottom: 1px solid var(--border-light);
}
.task-req {
  .meeko-eyebrow {
    margin-bottom: 12px;
  }
  ul {
    margin: 0;
    padding-left: 20px;
    li {
      font-size: 14px;
      color: var(--text-3);
      line-height: 1.9;
    }
  }
}

.essay-input {
  margin-bottom: 24px;
}
.upload-area {
  margin-bottom: 24px;
  padding: 20px 0;
  border-top: 1px solid var(--border-light);
  border-bottom: 1px solid var(--border-light);
  .meeko-eyebrow {
    margin-bottom: 12px;
  }
}
.submit-btn {
  width: 100%;
}
.regen-btn {
  margin-top: 16px;
}

.result-panel {
  padding: 40px;
  border: 1px solid var(--border-light);
  border-radius: var(--radius-md);
  background: var(--bg-page);
  text-align: center;
  .meeko-eyebrow {
    display: block;
    margin-bottom: 14px;
  }
  .panel-h3 {
    font-size: 18px;
    color: var(--text-1);
    margin: 0 0 24px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
  }
}
.result-stats {
  display: flex;
  justify-content: center;
  gap: 56px;
  padding: 24px 0;
  border-bottom: 1px solid var(--border-light);
  margin-bottom: 24px;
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
    font-size: 28px;
    font-weight: var(--fw-heavy);
    color: var(--text-1);
    letter-spacing: var(--tracking-tight);
    font-variant-numeric: tabular-nums;
  }
  .stat-pass {
    color: var(--text-1);
  }
}
.result-feedback {
  padding-bottom: 24px;
  margin-bottom: 24px;
  border-bottom: 1px solid var(--border-light);
  text-align: left;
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
.result-actions {
  display: flex;
  justify-content: center;
  gap: 24px;
  align-items: center;
}
.redo-btn {
  font-size: var(--fs-link);
}
</style>
