<template>
  <section class="narrative-report animate-fade-up" aria-labelledby="narrative-title">
    <div class="narrative-head">
      <div>
        <span class="meeko-eyebrow">LEARNING REVIEW</span>
        <h2 id="narrative-title">{{ report.title }}</h2>
        <p class="narrative-meta">{{ report.startDate }} — {{ report.endDate }} · 基于 {{ report.statistics.recordCount }} 次练习记录</p>
      </div>
      <button
        type="button"
        class="analysis-button"
        :disabled="analyzing || report.mode === 'AI' || !report.statistics.recordCount"
        @click="$emit('analyze')"
      >{{ analyzing ? '正在分析…' : report.mode === 'AI' ? '已生成 AI 分析' : '生成 AI 深入分析' }}</button>
    </div>

    <p v-if="analyzing" class="analysis-status" role="status">正在结合本期练习与批改反馈分析，已有数据报告可继续阅读。</p>
    <p v-if="analysisError" class="analysis-error" role="alert">{{ analysisError }}，已保留当前报告，可重试。</p>

    <div class="narrative-summary">
      <h3>本期结论</h3>
      <p>{{ report.summary }}</p>
    </div>
    <section v-for="section in report.sections" :key="section.key" class="narrative-section">
      <h3>{{ section.title }}</h3>
      <p v-for="(paragraph, index) in section.content.split('\n\n')" :key="index">{{ paragraph }}</p>
      <button v-if="section.evidenceIds.length" type="button" class="evidence-link text-action" @click="openEvidence(section.evidenceIds)">
        查看本段依据 · {{ section.evidenceIds.length }} 条记录
      </button>
    </section>

    <details v-if="report.evidence.length" id="report-evidence" ref="evidenceDetails" class="narrative-evidence">
      <summary>查看分析依据（{{ report.evidence.length }} 条代表记录）</summary>
      <p class="evidence-explanation">统计涵盖本期全部 {{ report.statistics.recordCount }} 次练习，以下列出用于解读的代表记录。</p>
      <ol>
        <li v-for="item in report.evidence" :key="item.recordId" :class="{ highlighted: selectedEvidence.includes(item.recordId) }">
          <div class="evidence-heading">{{ item.label }}练习 · #{{ item.recordId }} <span>{{ formatDate(item.recordedAt) }}</span></div>
          <p>
            <template v-if="item.totalCount != null">答对 {{ item.correctCount }}/{{ item.totalCount }} 题 · </template>
            {{ item.score == null ? '暂无评分' : `练习评分 ${item.score} 分` }}
          </p>
          <p v-if="item.weakPoints.length">反馈薄弱点：{{ item.weakPoints.join('、') }}</p>
          <p v-if="item.feedback" class="evidence-feedback">批改反馈：{{ item.feedback }}</p>
        </li>
      </ol>
    </details>

    <p class="report-notice">{{ report.notice }}</p>
    <div class="narrative-footer">
      <router-link to="/plan/overview" class="meeko-btn">前往学习计划 →</router-link>
      <span>学习建议尚未保存为计划，需在学习计划页确认。</span>
    </div>
  </section>
</template>

<script setup>
// @ts-check
/** @typedef {import('@/types/report').LearningReport} LearningReport */
import { ref } from 'vue'

defineProps({
  report: { type: /** @type {import('vue').PropType<LearningReport>} */ (Object), required: true },
  analyzing: { type: Boolean, default: false },
  analysisError: { type: String, default: '' }
})
defineEmits(['analyze'])
const evidenceDetails = ref(/** @type {HTMLDetailsElement | null} */ (null))
const selectedEvidence = ref(/** @type {number[]} */ ([]))
/** @param {number[]} ids */
const openEvidence = (ids) => {
  selectedEvidence.value = ids
  if (evidenceDetails.value) {
    evidenceDetails.value.open = true
    evidenceDetails.value.scrollIntoView({ behavior: 'smooth', block: 'nearest' })
  }
}
/** @param {string} value */
const formatDate = (value) => value.replace('T', ' ').slice(0, 16)
</script>

<style scoped lang="scss">
.narrative-report {
  scroll-margin-top: 80px;
  margin-top: 36px;
  padding: 32px;
  background: var(--bg-page);
  border: 1px solid var(--border-light);
  color: var(--text-1);
  overflow-wrap: anywhere;
}
.narrative-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 20px;
  flex-wrap: wrap;
  margin-bottom: 24px;
  h2 { font-size: 24px; margin: 6px 0 8px; }
}
.narrative-meta, .report-notice, .evidence-explanation {
  font-size: 13px;
  color: var(--text-2);
  line-height: 1.8;
}
.analysis-button {
  border: 1px solid var(--border);
  padding: 10px 14px;
  min-height: 44px;
  color: var(--text-1);
  font-size: 13px;
  &:disabled { color: var(--text-3); border-color: var(--border-light); cursor: default; }
  &:focus-visible { outline: 2px solid var(--primary); outline-offset: 3px; }
}
.narrative-summary { background: var(--bg-soft); padding: 20px; margin-bottom: 4px; }
.narrative-report h3 { font-size: 16px; font-weight: 600; margin-bottom: 10px; }
.narrative-summary p, .narrative-section p { font-size: 15px; line-height: 1.95; }
.narrative-section {
  padding: 24px 0;
  border-bottom: 1px solid var(--border-light);
  p + p { margin-top: 12px; }
}
.evidence-link { padding: 10px 0 0; text-align: left; min-height: 44px; }
.narrative-evidence {
  scroll-margin-top: 80px;
  margin-top: 20px;
  summary { padding: 12px 0; }
  ol { margin-top: 12px; }
  li {
    padding: 14px;
    margin-bottom: 8px;
    background: var(--bg-soft);
    border-left: 2px solid transparent;
    &.highlighted { border-left-color: var(--primary); }
  }
  p { font-size: 13px; line-height: 1.85; margin-top: 6px; }
}
.evidence-heading {
  display: flex;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 14px;
  span { color: var(--text-2); font-size: 12px; }
}
.evidence-feedback { white-space: pre-wrap; }
.report-notice { margin-top: 20px; }
.analysis-status, .analysis-error { margin-bottom: 16px; font-size: 14px; line-height: 1.8; }
.analysis-error { color: var(--danger); }
.narrative-footer {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 14px;
  margin-top: 20px;
  span { font-size: 12px; color: var(--text-2); }
}
@media (max-width: 600px) {
  .narrative-report { padding: 22px 16px; }
  .narrative-head { gap: 12px; h2 { font-size: 22px; } }
  .narrative-summary { padding: 16px; }
  .narrative-footer { align-items: flex-start; flex-direction: column; }
}
</style>
