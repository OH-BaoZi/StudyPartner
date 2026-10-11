<template>
  <div class="vocabulary-page tasks-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">VOCABULARY</span>
        <h1>背单词训练</h1>
        <p>{{ modeLabel }} · 高频词库 + 间隔重复，巩固词汇记忆</p>
      </div>

      <div class="batch-info animate-fade-up" v-if="batchCount > 1">
        <span class="batch-text"
          >第 {{ currentBatch + 1 }} / {{ batchCount }} 组 ({{ batchSize }} 词/组)，总共
          {{ totalWords }} 词</span
        >
      </div>

      <div class="word-card animate-fade-up" v-loading="loading">
        <div class="word-main">
          <h2 class="word">{{ currentWord.word }}</h2>
          <p class="phonetic">{{ currentWord.phonetic }}</p>
        </div>

        <!-- 第一步：判断认不认识 -->
        <div v-if="!answered" class="guess-section">
          <p class="guess-hint">这个单词你认识吗？</p>
          <div class="guess-actions">
            <button class="meeko-btn meeko-btn-ghost" @click="answerGuess(false)">不认识</button>
            <button class="meeko-btn" @click="answerGuess(true)">认识 →</button>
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
          <button class="meeko-btn next-word-btn" @click="nextWord">
            {{
              currentBatchIndex < wordList.length - 1
                ? '下一个 →'
                : isLastBatch
                  ? '完成训练 →'
                  : '提交本组 →'
            }}
          </button>
        </div>
      </div>

      <div class="progress-bar animate-fade-up">
        <span class="progress-text"
          >{{ currentBatchWordIndex + 1 }} / {{ currentBatchWords.length }} (本组)</span
        >
        <div class="progress-track">
          <div class="progress-fill" :style="{ width: batchProgressPercent + '%' }"></div>
        </div>
      </div>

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
import { ElMessage } from 'element-plus'
import { resolveLearningMode, learningModeLabel } from '@/utils/learningTaskMode'

const route = useRoute()
const router = useRouter()
const userStore = useStudentStore()
const planStore = usePlanStore()
const taskName = String(route.query.taskName || '背单词训练')
const taskMode = resolveLearningMode('VOCABULARY', taskName)
const modeLabel = learningModeLabel(taskMode)
const loading = ref(false)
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

// 总统计（跨批次累计）
const totalKnownCount = ref(0)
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

const currentBatchWordIndex = computed(() => {
  // 在整个词表中的位置（用于进度显示）
  return currentBatch.value * batchSize + currentBatchIndex.value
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

onMounted(async () => {
  const taskId = route.query.taskId
  loading.value = true
  try {
    if (taskId) {
      // 有任务ID：从计划任务加载
      const result = await learningAPI.startTask({
        studentId: userStore.getUserId,
        taskId: Number(taskId)
      })
      if (result?.material && Array.isArray(result.material) && result.material.length > 0) {
        allWords.value = result.material.map(convertWord)
      }
    } else {
      // 无任务ID：SM-2 复习队列（到期复习词优先 + 新词补位），分成 8 组每组 10 题
      const words = await learningAPI.getReviewQueue('CET4', 50)
      if (Array.isArray(words) && words.length > 0) {
        allWords.value = words.map(convertWord)
      }
    }
  } catch (error) {
    console.error('加载单词失败:', error)
  } finally {
    loading.value = false
    // 如果没有任何单词，兜底3条
    if (!allWords.value.length) {
      allWords.value = [
        {
          word: 'abandon',
          phonetic: '/əˈbændən/',
          meaning: 'v. 放弃；抛弃',
          example: 'He abandoned his family.',
          exampleTrans: '他抛弃了他的家人。'
        },
        {
          word: 'benefit',
          phonetic: '/ˈbenɪfɪt/',
          meaning: 'n. 利益；好处 v. 受益',
          example: 'Exercise benefits health.',
          exampleTrans: '锻炼有益健康。'
        },
        {
          word: 'context',
          phonetic: '/ˈkɒntekst/',
          meaning: 'n. 上下文；背景',
          example: 'Understand from context.',
          exampleTrans: '根据上下文理解。'
        }
      ]
    }
    totalWordsCount.value = allWords.value.length
  }
})

// SM-2 逐词结果累积：{wordId, quality, word, meaning}，每组提交时回写
const reviewResults = []

const answerGuess = (known) => {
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
  if (currentBatchIndex.value < wordList.value.length - 1) {
    // 本批还有下一个
    currentBatchIndex.value++
    answered.value = false
    answeredCorrect.value = false
  } else {
    // 本批已完成
    totalKnownCount.value += batchKnownCount.value

    if (isLastBatch.value) {
      // 最后一组：提交总结果
      await submitAll()
    } else {
      // 提交当前组结果，进入下一组
      await submitBatch()
    }
  }
}

// 提交当前批次（冷存储，记录进度）
const submitBatch = async () => {
  ElMessage.success(
    `第 ${currentBatch.value + 1} 组完成，认识 ${batchKnownCount.value}/${batchSize} 词`
  )
  await flushReviewResults()
  // 重置批内状态，进入下一批
  currentBatch.value++
  currentBatchIndex.value = 0
  batchKnownCount.value = 0
  answered.value = false
  answeredCorrect.value = false
}

// 把累积的逐词结果回写给后端（SM-2 调度 + 不认识的词进错题本），失败静默不阻塞训练
const flushReviewResults = async (completed = false) => {
  if (!reviewResults.length) return
  const payload = reviewResults.splice(0, reviewResults.length)
  try {
    await learningAPI.submitReviewResult({
      results: payload,
      completed,
      knownCount: totalKnownCount.value,
      totalCount: totalWordsCount.value
    })
  } catch (e) {
    console.error('复习结果回写失败:', e)
  }
}

// 全部完成
const submitAll = async () => {
  const taskId = route.query.taskId
  try {
    await flushReviewResults(!taskId)
    if (taskId) {
      const result = await learningAPI.submitTask({
        studentId: userStore.getUserId,
        taskId: Number(taskId),
        duration: Math.ceil(totalWordsCount.value / 10) * 5,
        correctCount: totalKnownCount.value,
        totalCount: totalWordsCount.value
      })
      const points = result?.points || 0
      if (points > 0) {
        ElMessage.success(
          `全部完成！共 ${totalWordsCount.value} 词，认识 ${totalKnownCount.value} 词，+${points} 积分`
        )
      } else {
        ElMessage.success(
          `全部完成！共 ${totalWordsCount.value} 词，认识 ${totalKnownCount.value} 词`
        )
      }
    }
    const slot = route.query.slot
    const moduleId = route.query.moduleId
    if (slot && moduleId) {
      planStore.setItemComplete(slot, moduleId, true)
    }
    router.push('/learning/tasks')
  } catch (error) {
    console.error('提交失败:', error)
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
}
.word {
  font-size: 48px;
  color: var(--text-1);
  margin: 0 0 10px;
  font-weight: var(--fw-heavy);
  letter-spacing: var(--tracking-tight);
}
.phonetic {
  font-size: 18px;
  color: var(--text-3);
  margin: 0;
  font-variant-numeric: tabular-nums;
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
</style>
