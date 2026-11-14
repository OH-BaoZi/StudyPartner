<!-- Translation.vue - AI 根据学情生成翻译题目 -->
<template>
  <div class="translation-page tasks-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">TRANSLATION</span>
        <h1>翻译训练</h1>
        <p>AI 根据学情生成翻译题目，从准确性、流畅度与用词三方面评估</p>
      </div>

      <!-- 方向切换 -->
      <div class="direction-tabs animate-fade-up">
        <button
          v-for="dir in directions"
          :key="dir.value"
          class="dir-tab"
          :class="{ active: direction === dir.value }"
          @click="switchDirection(dir)"
        >
          <span class="dir-icon">{{ dir.icon }}</span>
          <span class="dir-name">{{ dir.name }}</span>
        </button>
      </div>

      <div class="translation-grid">
        <!-- 原文 -->
        <section class="source-panel animate-fade-up">
          <div class="panel-head">
            <span class="meeko-eyebrow">SOURCE</span>
            <button
              class="meeko-link refresh-btn"
              @click="generateSource"
              :disabled="sourceLoading"
            >
              {{ sourceLoading ? 'AI 生成中...' : '换一题 →' }}
            </button>
          </div>
          <h2 class="section-h2">{{ direction === 'en2zh' ? '英文原文' : '中文原文' }}</h2>
          <TaskGenerating v-if="sourceLoading" title="AI 正在生成翻译题目" compact />
          <template v-else>
            <p class="source-text">{{ sourceText || '点击"换一题"生成翻译题目' }}</p>
            <div class="task-req">
              <span class="meeko-eyebrow">REQUIREMENTS</span>
              <ul>
                <li v-for="(r, i) in requirements" :key="i">{{ r }}</li>
              </ul>
            </div>
          </template>
        </section>

        <!-- 译文 -->
        <section class="submit-panel animate-fade-up" style="animation-delay: 0.1s">
          <span class="meeko-eyebrow">TARGET</span>
          <h3 class="panel-h3">你的译文</h3>
          <el-input
            v-model="translationText"
            type="textarea"
            :rows="10"
            placeholder="在此输入你的译文，或上传 doc/pdf/txt 文件"
            class="trans-input"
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
            :disabled="submitting || !practiceId || sourceLoading || (!translationText && !uploadFile)"
            @click="submitTranslation"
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
          <button v-if="result.completed && result.recordSaved" class="meeko-btn" @click="confirmDone">确认完成 →</button>
          <button class="meeko-link redo-btn" @click="resetSubmission">重新提交</button>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useStudyTimer } from '@/composables/useStudyTimer'
import { ElMessage } from 'element-plus'
import { useStudentStore } from '@/stores/modules/student'
import { usePlanStore } from '@/stores/modules/plan'
import { learningAPI } from '@/api/modules/learning'
import TaskGenerating from '@/components/learning/TaskGenerating.vue'
import { planAPI } from '@/api/modules/plan'

const studyTime = useStudyTimer()
const route = useRoute()
const router = useRouter()
const userStore = useStudentStore()
const planStore = usePlanStore()

const directions = [
  { value: 'en2zh', name: '英译中', icon: 'EN → 中' },
  { value: 'zh2en', name: '中译英', icon: '中 → EN' }
]

const direction = ref(
  route.query.taskName && route.query.taskName.includes('中英') ? 'zh2en' : 'en2zh'
)
const sourceText = ref('')
const sourceReq = ref('')
const practiceId = ref('')
const sourceLoading = ref(false)
const translationText = ref('')
const uploadFile = ref(null)
const submitting = ref(false)
const result = ref(null)

const requirements = ['完整覆盖原文，无漏译', '用词准确，表达自然', '语法正确，句式通顺']

onMounted(() => {
  generateSource()
})

async function generateSource() {
  sourceLoading.value = true
  try {
    const res = await learningAPI.generateTranslationSource({
      direction: direction.value,
      taskId: route.query.taskId ? Number(route.query.taskId) : null,
      studentId: userStore.getUserId
    })
    const data = res?.data || res
    practiceId.value = data.practiceId
    sourceText.value = data?.sourceText || ''
    sourceReq.value = data?.requirement || ''
  } catch (e) {
    console.error('生成翻译题目失败:', e)
    ElMessage.error('翻译材料生成失败，请重试')
  } finally {
    sourceLoading.value = false
  }
}

const switchDirection = (dir) => {
  direction.value = dir.value
  resetSubmission()
  generateSource()
}

const onFileChange = (file) => {
  uploadFile.value = file.raw
}
const onFileRemove = () => {
  uploadFile.value = null
}

const buildTaskDetail = () => {
  const dirLabel = direction.value === 'en2zh' ? '英译中' : '中译英'
  return `翻译方向：${dirLabel}。${sourceReq.value}\n【原文】${sourceText.value}\n${requirements.join('；')}`
}

const submitTranslation = async () => {
  if (!translationText.value && !uploadFile.value) {
    ElMessage.warning('请输入译文或上传文件')
    return
  }
  submitting.value = true
  result.value = null
  const taskName = `${direction.value === 'en2zh' ? '英译中' : '中译英'}翻译训练`
  try {
    let formData
    if (uploadFile.value) {
      formData = new FormData()
      formData.append('file', uploadFile.value)
    } else {
      const blob = new Blob([translationText.value], { type: 'text/plain' })
      const file = new File([blob], 'translation.txt', { type: 'text/plain' })
      formData = new FormData()
      formData.append('file', file)
    }
    formData.append('taskName', taskName)
    formData.append('taskType', 'TRANSLATION')
    formData.append('practiceId', practiceId.value)
    formData.append('duration', studyTime.minutes())
    if (route.query.taskId) formData.append('taskId', route.query.taskId)
    formData.append('taskDetail', buildTaskDetail())
    const data = await planAPI.verifySubmission(formData)
    result.value = data
  } catch (e) {
    console.error(e)
    ElMessage.error('AI 评估失败: ' + (e.message || '未知错误'))
  } finally {
    submitting.value = false
  }
}

const resetSubmission = () => {
  result.value = null
  translationText.value = ''
  uploadFile.value = null
}

const confirmDone = () => {
  if (!result.value?.recordSaved || !result.value?.completed) return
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
.translation-page {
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
  margin-bottom: 32px;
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

/* 方向切换 */
.direction-tabs {
  display: flex;
  justify-content: center;
  gap: 8px;
  margin-bottom: 40px;
}
.dir-tab {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 12px 24px;
  background: transparent;
  border: 1px solid var(--border-light);
  cursor: pointer;
  font-family: inherit;
  transition: var(--transition);
  &:hover {
    border-color: var(--text-1);
  }
  &.active {
    border-color: var(--text-1);
    background: var(--text-1);
    color: #fff;
  }
  .dir-icon {
    font-size: 13px;
    font-weight: var(--fw-heavy);
    letter-spacing: 0.05em;
  }
  .dir-name {
    font-size: 14px;
    font-weight: var(--fw-medium);
    letter-spacing: var(--tracking-tight);
  }
}

.translation-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 48px;
  margin-bottom: 48px;
}
@media (max-width: 768px) {
  .translation-grid {
    grid-template-columns: 1fr;
    gap: 32px;
  }
}

.source-panel,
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

.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  .meeko-eyebrow {
    margin-bottom: 0;
  }
  .refresh-btn {
    font-size: var(--fs-link);
  }
}

.source-text {
  font-size: 16px;
  color: var(--text-2);
  line-height: 1.9;
  margin: 0 0 24px;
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

.trans-input {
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
