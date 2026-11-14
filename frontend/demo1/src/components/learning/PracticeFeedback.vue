<template>
  <section v-if="feedbackItems.length" class="practice-feedback" aria-label="逐题反馈">
    <header class="feedback-heading">
      <h3>
        逐题反馈 <span class="question-count">共 {{ feedbackItems.length }} 题</span>
      </h3>
      <p>回看题目与作答，点击查看详细解析</p>
    </header>

    <div class="feedback-list">
      <article v-for="(item, index) in feedbackItems" :key="item.questionId" class="question-card">
        <div class="question-heading">
          <span class="question-number">第 {{ index + 1 }} 题</span>
          <span class="result-badge" :class="item.correct ? 'is-correct' : 'is-incorrect'">
            <span class="result-icon" aria-hidden="true">
              <Check v-if="item.correct" />
              <Close v-else />
            </span>
            {{ item.correct ? '回答正确' : '回答错误' }}
          </span>
        </div>

        <p class="question-stem">{{ item.stem }}</p>
        <ul v-if="item.options.length" class="question-options" aria-label="题目选项">
          <li v-for="option in item.options" :key="option.letter" class="question-option">
            <span class="option-letter">{{ option.letter }}</span>
            <span>{{ option.text }}</span>
          </li>
        </ul>

        <dl class="answer-comparison">
          <div class="answer-entry" :class="item.correct ? 'is-correct' : 'is-incorrect'">
            <dt>你的答案</dt>
            <dd>
              <strong>{{ item.userAnswer || '未作答' }}</strong>
              <span>{{ item.userAnswerText }}</span>
            </dd>
          </div>
          <div class="answer-entry standard-answer is-correct">
            <dt>标准答案</dt>
            <dd>
              <strong>{{ item.correctAnswer || '暂未提供' }}</strong>
              <span>{{ item.correctAnswerText }}</span>
            </dd>
          </div>
        </dl>

        <div class="question-footer">
          <span v-if="item.knowledgePoint" class="knowledge-point">{{ item.knowledgePoint }}</span>
          <button
            type="button"
            class="analysis-button"
            :aria-label="`查看第 ${index + 1} 题解析`"
            @click="openAnalysis(index)"
          >
            查看解析 <span class="result-icon" aria-hidden="true"><ArrowRight /></span>
          </button>
        </div>
      </article>
    </div>

    <el-drawer
      v-model="analysisVisible"
      :title="`第 ${(selectedIndex ?? 0) + 1} 题 · 答案解析`"
      size="min(520px, 100vw)"
      append-to-body
      destroy-on-close
    >
      <div v-if="selectedItem" class="analysis-content">
        <section class="analysis-question">
          <h4>题目回顾</h4>
          <p class="question-stem">{{ selectedItem.stem }}</p>
          <dl class="drawer-answers">
            <div :class="selectedItem.correct ? 'is-correct' : 'is-incorrect'">
              <dt>你的答案</dt>
              <dd>
                {{ answerLabel(selectedItem.userAnswer, selectedItem.userAnswerText, '未作答') }}
              </dd>
            </div>
            <div class="is-correct">
              <dt>标准答案</dt>
              <dd>
                {{
                  answerLabel(
                    selectedItem.correctAnswer,
                    selectedItem.correctAnswerText,
                    '暂未提供'
                  )
                }}
              </dd>
            </div>
          </dl>
        </section>
        <section class="analysis-section">
          <h4>详细解析</h4>
          <p class="analysis-text">{{ selectedItem.analysis?.trim() || '暂无解析' }}</p>
        </section>
        <section v-if="selectedItem.evidenceQuote" class="analysis-section">
          <h4>原文依据</h4>
          <blockquote>{{ selectedItem.evidenceQuote }}</blockquote>
        </section>
        <section v-if="selectedItem.knowledgePoint" class="analysis-section">
          <h4>相关知识点</h4>
          <span class="knowledge-point">{{ selectedItem.knowledgePoint }}</span>
        </section>
      </div>
    </el-drawer>
  </section>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { ArrowRight, Check, Close } from '@element-plus/icons-vue'
import { ElDrawer } from 'element-plus'
import 'element-plus/es/components/drawer/style/css'

/**
 * @typedef {Object} PracticeQuestion
 * @property {string | number} questionId
 * @property {string} [stem]
 * @property {string[]} [options]
 */

/**
 * @typedef {Object} FeedbackDetail
 * @property {string | number} questionId
 * @property {boolean} correct
 * @property {string | null} [userAnswer]
 * @property {string | null} [correctAnswer]
 * @property {string | null} [analysis]
 * @property {string | null} [knowledgePoint]
 * @property {string | null} [evidenceQuote]
 */

const props = defineProps({
  details: {
    type: /** @type {import('vue').PropType<FeedbackDetail[]>} */ (Array),
    default: () => []
  },
  questions: {
    type: /** @type {import('vue').PropType<PracticeQuestion[]>} */ (Array),
    default: () => []
  }
})

const analysisVisible = ref(false)
/** @type {import('vue').Ref<number | null>} */
const selectedIndex = ref(null)

const feedbackItems = computed(() => {
  const questionsById = new Map(
    props.questions.map((question) => [String(question.questionId), question])
  )
  return props.details.map((item) => {
    const question = questionsById.get(String(item.questionId))
    const options = (question?.options || []).map((option, index) => {
      const match = option.match(/^([A-Z])[.、:：)）]\s*/i)
      return {
        letter: match ? match[1].toUpperCase() : String.fromCharCode(65 + index),
        text: match ? option.slice(match[0].length) : option
      }
    })
    const optionText = (answer) =>
      options.find((option) => option.letter === answer?.trim().toUpperCase())?.text || ''
    return {
      ...item,
      stem: question?.stem || '题目内容暂不可用',
      options,
      userAnswerText: optionText(item.userAnswer),
      correctAnswerText: optionText(item.correctAnswer)
    }
  })
})

const selectedItem = computed(() =>
  selectedIndex.value === null ? null : feedbackItems.value[selectedIndex.value]
)

function openAnalysis(index) {
  selectedIndex.value = index
  analysisVisible.value = true
}

function answerLabel(answer, text, fallback) {
  return answer ? `${answer}${text ? ` · ${text}` : ''}` : fallback
}

watch(
  () => props.details,
  () => {
    analysisVisible.value = false
  }
)
</script>

<style scoped>
.practice-feedback {
  --feedback-success: var(--success, #1a8348);
  --feedback-danger: var(--danger, #b91c1c);
  margin: 28px 0;
  text-align: left;
}

.feedback-heading {
  margin-bottom: 18px;
}
.feedback-heading h3 {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin: 0;
  color: var(--text-1);
  font-size: 18px;
  font-weight: 600;
}
.question-count {
  padding: 3px 9px;
  border-radius: 6px;
  background: var(--bg-muted, #f5f5f5);
  color: var(--text-2, #4a4a4a);
  font-size: 12px;
  font-weight: 400;
}
.feedback-heading p {
  margin: 8px 0 0;
  color: var(--text-2, #4a4a4a);
  font-size: 13px;
  line-height: 1.6;
}
.feedback-list {
  display: grid;
  gap: 16px;
}
.question-card {
  min-width: 0;
  padding: 22px;
  border: 1px solid var(--border-light, #e6e6e6);
  border-radius: 12px;
  background: var(--bg-card, #fff);
}
.question-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.question-number {
  color: var(--text-2, #4a4a4a);
  font-size: 13px;
  font-weight: 600;
}
.result-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 9px;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 500;
  white-space: nowrap;
}
.result-badge svg,
.analysis-button svg {
  width: 15px;
  height: 15px;
  flex-shrink: 0;
}
.result-icon {
  display: inline-flex;
  align-items: center;
}
.is-correct {
  color: var(--feedback-success, var(--success, #1a8348));
}
.is-incorrect {
  color: var(--feedback-danger, var(--danger, #b91c1c));
}
.result-badge.is-correct,
.answer-entry.is-correct {
  background: #f0f9f3;
}
.result-badge.is-incorrect,
.answer-entry.is-incorrect {
  background: #fff3f2;
}
.question-stem {
  margin: 16px 0;
  color: var(--text-1, #1d1d1d);
  font-size: 16px;
  font-weight: 500;
  line-height: 1.8;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.question-options {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 20px;
  margin: 0 0 20px;
  padding: 0;
  list-style: none;
}
.question-option {
  display: flex;
  align-items: baseline;
  gap: 9px;
  min-width: 0;
  color: var(--text-2, #4a4a4a);
  font-size: 14px;
  line-height: 1.7;
  overflow-wrap: anywhere;
}
.option-letter {
  flex-shrink: 0;
  color: var(--text-3, #737373);
  font-size: 13px;
  font-weight: 600;
}
.answer-comparison {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  margin: 0;
}
.answer-entry {
  min-width: 0;
  padding: 12px 14px;
  border-radius: 8px;
}
.answer-entry dt {
  margin-bottom: 6px;
  font-size: 12px;
}
.answer-entry dd {
  display: flex;
  align-items: baseline;
  gap: 9px;
  margin: 0;
  line-height: 1.6;
  overflow-wrap: anywhere;
}
.answer-entry strong {
  flex-shrink: 0;
  font-size: 18px;
  font-weight: 600;
}
.answer-entry dd span {
  font-size: 13px;
}
.question-footer {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 16px;
}
.knowledge-point {
  display: inline-block;
  max-width: 100%;
  padding: 4px 9px;
  border-radius: 5px;
  background: var(--bg-muted, #f5f5f5);
  color: var(--text-2, #4a4a4a);
  font-size: 12px;
  line-height: 1.6;
  overflow-wrap: anywhere;
}
.analysis-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-height: 36px;
  margin-left: auto;
  padding: 6px 10px;
  border: 1px solid var(--border-light, #e6e6e6);
  border-radius: 6px;
  background: var(--bg-card, #fff);
  color: var(--text-1, #1d1d1d);
  font-family: inherit;
  font-size: 13px;
  cursor: pointer;
  transition:
    background-color 0.15s,
    border-color 0.15s;
}
.analysis-button:hover {
  border-color: var(--text-1, #1d1d1d);
  background: var(--bg-muted, #f5f5f5);
}
.analysis-button:focus-visible {
  outline: 2px solid var(--text-1, #1d1d1d);
  outline-offset: 3px;
}
.analysis-content {
  color: var(--text-1, #1d1d1d);
  text-align: left;
}
.analysis-content h4 {
  margin: 0 0 12px;
  color: var(--text-2, #4a4a4a);
  font-size: 13px;
  font-weight: 600;
}
.analysis-question {
  padding: 18px;
  border: 1px solid var(--border-light, #e6e6e6);
  border-radius: 10px;
  background: var(--bg-muted, #fafafa);
}
.analysis-question .question-stem {
  margin-top: 0;
  font-size: 15px;
}
.drawer-answers {
  display: grid;
  gap: 12px;
  margin: 0;
}
.drawer-answers > div {
  display: grid;
  grid-template-columns: 60px minmax(0, 1fr);
  gap: 10px;
  font-size: 13px;
  line-height: 1.7;
}
.drawer-answers dd {
  margin: 0;
  font-weight: 500;
  overflow-wrap: anywhere;
}
.analysis-section {
  margin-top: 28px;
}
.analysis-text,
.analysis-section blockquote {
  margin: 0;
  font-size: 15px;
  line-height: 1.9;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.analysis-section blockquote {
  padding: 12px 16px;
  border-left: 3px solid var(--border-light, #e6e6e6);
  background: var(--bg-muted, #fafafa);
  color: var(--text-2, #4a4a4a);
}

@media (max-width: 600px) {
  .question-card {
    padding: 16px;
  }
  .question-options,
  .answer-comparison {
    grid-template-columns: minmax(0, 1fr);
  }
  .question-options {
    gap: 8px;
  }
  .answer-entry {
    padding: 10px 12px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .analysis-button {
    transition: none;
  }
}
</style>
