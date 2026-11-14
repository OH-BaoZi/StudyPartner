<template>
  <div class="vocabulary-page tasks-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">VOCABULARY</span>
        <h1>背单词训练</h1>
        <p>高频词库 + 间隔重复，巩固词汇记忆</p>
      </div>

      <div class="batch-info animate-fade-up" v-if="batchCount > 1">
        <span class="batch-text"
          >第 {{ currentBatch + 1 }} / {{ batchCount }} 组 ({{ batchSize }} 词/组)，总共
          {{ totalWords }} 词</span
        >
      </div>

      <div v-if="loadError" class="load-error" role="alert">
        <p>{{ loadError }}</p>
        <button class="meeko-btn meeko-btn-ghost" @click="loadWords">重新加载</button>
      </div>
      <el-empty v-else-if="!loading && !allWords.length" description="暂无可训练词汇">
        <button class="meeko-btn meeko-btn-ghost" @click="loadWords">重新加载</button>
      </el-empty>
      <div v-else class="word-card animate-fade-up" v-loading="loading">
        <div class="word-main">
          <h2 class="word">{{ currentWord.word }}</h2>
          <p class="phonetic">{{ currentWord.phonetic }}</p>
        </div>

        <!-- 第一步：判断认不认识 -->
        <div v-if="!answered" class="guess-section">
          <p class="guess-hint">这个单词你认识吗？</p>
          <div class="guess-actions">
            <button class="meeko-btn meeko-btn-ghost" @click="answerGuess(false)" :disabled="loading || submitting">不认识</button>
            <button class="meeko-btn" @click="answerGuess(true)" :disabled="loading || submitting">认识 →</button>
          </div>
        </div>

        <!-- 第二步：显示释义 + 确认 -->
        <div v-else class="meaning-section">
          <div class="meaning">
            <span class="meeko-eyebrow">MEANING</span>
            <p class="meaning-text">{{ currentWord.meaning }}</p>
            <div class="example-block">
              <p class="example">{{ currentWord.example }}</p>
              <p class="example-trans">{{ currentWord.exampleTrans }}</p>
            </div>
          </div>
          <div class="confirm-row">
            <span class="confirm-tag" :class="answeredCorrect ? 'tag-correct' : 'tag-wrong'">
              {{ answeredCorrect ? '✓ 已标记：认识' : '✗ 已标记：不认识' }}
            </span>
          </div>
          <button class="meeko-btn next-word-btn" @click="nextWord" :disabled="submitting">
            {{
              submitting
                ? '保存中…'
                : currentBatchIndex < wordList.length - 1
                  ? '下一个 →'
                  : isLastBatch
                    ? '完成训练 →'
                    : '下一组 →'
            }}
          </button>
        </div>
      </div>

      <div v-if="allWords.length" class="progress-bar animate-fade-up">
        <span class="progress-text"
          >{{ currentBatchIndex + 1 }} / {{ currentBatchWords.length }} (本组)</span
        >
        <div class="progress-track">
          <div class="progress-fill" :style="{ width: batchProgressPercent + '%' }"></div>
        </div>
      </div>

      <p v-if="allWords.length" class="review-note">自评用于安排间隔复习，不计入能力评分。</p>
      <div class="back-link animate-fade-up">
        <a class="meeko-link" @click="$router.push('/learning/tasks')">← 返回学习中心</a>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useStudentStore } from '@/stores/modules/student'
import { usePlanStore } from '@/stores/modules/plan'
import { learningAPI } from '@/api/modules/learning'
import { useStudyTimer } from '@/composables/useStudyTimer'
import { ElMessage } from 'element-plus'

const route = useRoute()
const router = useRouter()
const userStore = useStudentStore()
const planStore = usePlanStore()
const loading = ref(false)
const loadError = ref('')
const submitting = ref(false)
const requestId = crypto.randomUUID()
const studyTime = useStudyTimer()
const answered = ref(false)
const answeredCorrect = ref(false)

// 每批题数
const batchSize = 10

// 完整单词列表（全部）
const allWords = ref([])
// 当前批次（单词列表的子集，由 currentBatch 决定）
const currentBatch = ref(0)

// 当前批次内索引
const currentBatchIndex = ref(0)
const batchKnownCount = ref(0)

const totalWordsCount = ref(0)

// 计算属性
const batchCount = computed(() => {
  if (!allWords.value.length) return 0
  return Math.ceil(allWords.value.length / batchSize)
})

const totalWords = computed(() => allWords.value.length)

const isLastBatch = computed(() => currentBatch.value >= batchCount.value - 1)

const currentBatchWords = computed(() => {
  const start = currentBatch.value * batchSize
  const end = Math.min(start + batchSize, allWords.value.length)
  return allWords.value.slice(start, end)
})

const wordList = computed(() => currentBatchWords.value)

const currentWord = computed(() => {
  return wordList.value[currentBatchIndex.value] || {}
})

const batchProgressPercent = computed(() => {
  const len = wordList.value.length
  if (!len) return 0
  return Math.round(((currentBatchIndex.value + 1) / len) * 100)
})

// 将后端 Word 对象转换为前端训练结构
const convertWord = (backendWord) => {
  let example = ''
  let exampleTrans = ''
  if (backendWord.examples) {
    try {
      const arr = JSON.parse(backendWord.examples)
      if (arr && arr.length > 0) {
        example = arr[0].sentence || ''
        exampleTrans = arr[0].translation || ''
      }
    } catch (e) {
      // ignore
    }
  }
  return {
    id: backendWord.id,
    word: backendWord.word,
    phonetic: backendWord.phonetic || '',
    meaning: backendWord.translation || '',
    example,
    exampleTrans
  }
}

const loadWords = async () => {
  if (loading.value) return
  const taskId = route.query.taskId
  loading.value = true
  loadError.value = ''
  try {
    if (taskId) {
      // 有任务ID：从计划任务加载
      const result = await learningAPI.startTask({
        studentId: userStore.getUserId,
        taskId: Number(taskId)
      })
      if (!Array.isArray(result?.material)) throw new Error('暂时无法加载任务词汇，请稍后重试')
      allWords.value = result.material.map(convertWord)
    } else {
      // 无任务ID：到期复习词优先，新词补位，每组10词。
      const words = await learningAPI.getReviewQueue('CET4', 50)
      if (Array.isArray(words) && words.length > 0) {
        allWords.value = words.map(convertWord)
      }
    }
  } catch (error) {
    console.error('加载单词失败:', error)
    loadError.value = error.message || '单词加载失败，请重试'
  } finally {
    loading.value = false
    totalWordsCount.value = allWords.value.length
  }
}

onMounted(loadWords)

// 本轮逐词结果保留至最终提交成功，失败时使用同一请求标识重试。
const reviewResults = []

const answerGuess = (known) => {
  if (answered.value || loading.value || submitting.value || !currentWord.value.id) return
  answeredCorrect.value = known
  answered.value = true
  if (known) batchKnownCount.value++
  // 记录本词的质量分：认识=5 / 不认识=1（供 SM-2 调度与错题本）
  if (currentWord.value?.id) {
    reviewResults.push({
      wordId: currentWord.value.id,
      quality: known ? 5 : 1,
      word: currentWord.value.word,
      meaning: currentWord.value.meaning
    })
  }
}

const nextWord = async () => {
  if (!answered.value || submitting.value) return
  if (currentBatchIndex.value < wordList.value.length - 1) {
    // 本批还有下一个
    currentBatchIndex.value++
    answered.value = false
    answeredCorrect.value = false
  } else {
    // 本批已完成
    // 所有批次保留逐词结果，完成后一次性提交，重试不会累加统计。

    if (isLastBatch.value) {
      // 最后一组：提交总结果
      await submitAll()
    } else {
      // 提交当前组结果，进入下一组
      await submitBatch()
    }
  }
}

// 切换到下一组；最终完成后统一保存。
const submitBatch = async () => {
  ElMessage.success(
    `第 ${currentBatch.value + 1} 组完成，认识 ${batchKnownCount.value}/${batchSize} 词`
  )
  // 重置批内状态，进入下一批
  currentBatch.value++
  currentBatchIndex.value = 0
  batchKnownCount.value = 0
  answered.value = false
  answeredCorrect.value = false
}

// 完成时一次性提交所有批次；失败保留原请求标识和作答以便安全重试。
const flushReviewResults = (completed) => learningAPI.submitReviewResult({
  requestId,
  taskId: route.query.taskId ? Number(route.query.taskId) : undefined,
  results: reviewResults.map(({ wordId, quality }) => ({ wordId, quality })),
  completed, duration: studyTime.minutes()
})

// 全部完成
const submitAll = async () => {
  const taskId = route.query.taskId
  submitting.value = true
  const knownCount = reviewResults.filter(item => item.quality >= 4).length
  try {
    const result = await flushReviewResults(true)
    const points = result?.points || 0
    ElMessage.success(
      `全部完成！共 ${totalWordsCount.value} 词，认识 ${knownCount} 词${points > 0 ? `，+${points} 积分` : ''}`
    )
    if (taskId) await planStore.loadTodayPlan(userStore.getUserId)
    router.push('/learning/tasks')
  } catch (error) {
    console.error('提交失败:', error)
    ElMessage.error('保存失败，作答已保留，请再次点击完成训练重试')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped lang="scss">
.vocabulary-page {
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

.batch-info {
  margin-bottom: 24px;
  text-align: center;
  .batch-text {
    font-size: 14px;
    color: var(--text-3);
    letter-spacing: var(--tracking-tight);
  }
}

.word-card {
  text-align: center;
  padding: 64px 40px;
  min-height: 360px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  border: 1px solid var(--border-light);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.word-main {
  margin-bottom: 40px;
  max-width: 100%;
  min-width: 0;
}
.word {
  font-size: 48px;
  color: var(--text-1);
  margin: 0 0 10px;
  font-weight: var(--fw-heavy);
  letter-spacing: var(--tracking-tight);
  overflow-wrap: anywhere;
}
.phonetic {
  font-size: 18px;
  color: var(--text-3);
  margin: 0;
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}

.guess-section {
  width: 100%;
  max-width: 480px;
}
.guess-hint {
  font-size: 15px;
  color: var(--text-3);
  margin: 0 0 28px;
  letter-spacing: var(--tracking-tight);
}
.guess-actions {
  display: flex;
  justify-content: center;
  gap: 16px;
}

.meaning-section {
  width: 100%;
  max-width: 480px;
}
.meaning {
  padding: 28px;
  border: 1px solid var(--border-light);
  border-radius: var(--radius-sm);
  margin-bottom: 24px;
  text-align: left;
  .meeko-eyebrow {
    display: block;
    margin-bottom: 12px;
  }
  .meaning-text {
    font-size: 18px;
    color: var(--text-1);
    margin: 0 0 14px;
    font-weight: var(--fw-medium);
    line-height: 1.6;
  }
  .example-block {
    padding-top: 10px;
    border-top: 1px solid var(--border-light);
  }
  .example {
    font-size: 14px;
    color: var(--text-2);
    font-style: italic;
    margin: 0 0 6px;
    line-height: 1.6;
  }
  .example-trans {
    font-size: 13px;
    color: var(--text-3);
    margin: 0;
    line-height: 1.6;
  }
}

.confirm-row {
  margin-bottom: 24px;
}
.confirm-tag {
  display: inline-block;
  font-size: 13px;
  font-weight: var(--fw-medium);
  letter-spacing: var(--tracking-tight);
  padding: 4px 12px;
  border-radius: var(--radius-sm);
  &.tag-correct {
    color: var(--text-1);
    background: #f0f0f0;
  }
  &.tag-wrong {
    color: var(--text-3);
    background: #fafafa;
  }
}

.next-word-btn {
  width: 100%;
}

.progress-bar {
  margin-top: 32px;
  text-align: center;
}
.progress-text {
  font-size: var(--fs-small);
  color: var(--text-3);
  font-variant-numeric: tabular-nums;
  letter-spacing: var(--tracking-tight);
  display: block;
  margin-bottom: 10px;
}
.progress-track {
  width: 100%;
  height: 2px;
  background: var(--border-light);
  overflow: hidden;
}
.progress-fill {
  height: 100%;
  background: var(--text-1);
  transition: width 0.4s ease;
}

.back-link {
  margin-top: 32px;
  text-align: center;
}

.load-error {
  text-align: center;
  p {
    margin-bottom: 20px;
    color: var(--text-2);
  }
}
.review-note {
  margin-top: 16px;
  text-align: center;
  font-size: var(--fs-small);
  color: var(--text-3);
}

@media (max-width: 600px) {
  .word-card {
    padding: 32px 16px;
  }
  .word {
    font-size: clamp(22px, 7vw, 36px);
  }
  .guess-actions .meeko-btn {
    flex: 1;
    min-width: 0;
    padding-inline: 12px;
    white-space: nowrap;
  }
}
</style>
