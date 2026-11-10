<template>
  <details class="recommendation-evidence" @click.stop>
    <summary>{{ label }}</summary>
    <template v-if="evidence">
      <p>{{ evidence.summary }}</p>
      <p v-if="evidence.capturedAt">生成时快照：{{ evidence.capturedAt }}</p>
      <ul v-if="evidence.facts.length">
        <li v-for="(fact, index) in evidence.facts" :key="index">
          {{ fact.description }}
          <span v-if="fact.knowledgeId"> · 知识点 {{ fact.knowledgeId }}</span>
          <span v-if="fact.profileId"> · 画像 #{{ fact.profileId }}</span>
          <span v-if="fact.recordedAt"> · {{ fact.recordedAt }}</span>
        </li>
      </ul>
      <template v-if="evidence.changeReason">
        <p>{{ evidence.changeReason }}</p>
        <p v-if="evidence.previousPlanId">上一份计划 #{{ evidence.previousPlanId }}</p>
        <p v-if="evidence.retainedTasks?.length">保留：{{ evidence.retainedTasks.join('、') }}</p>
        <p v-if="evidence.addedTasks?.length">新增：{{ evidence.addedTasks.join('、') }}</p>
        <p v-if="evidence.removedTasks?.length">移除：{{ evidence.removedTasks.join('、') }}</p>
      </template>
    </template>
    <p v-else>这份旧计划没有保存推荐依据快照，可重新确认生成以使用最新学情。</p>
  </details>
</template>

<script setup>
// @ts-check
defineProps({
  evidence: { type: /** @type {import('vue').PropType<import('@/types/learning').RecommendationEvidence | null>} */ (Object), default: null },
  label: { type: String, default: '为什么推荐' }
})
</script>

<style scoped>
.recommendation-evidence { font-size: 12px; color: var(--text-2); margin: 8px 0; max-width: 100%; overflow-wrap: anywhere; }
summary { cursor: pointer; color: var(--primary); }
p { margin: 8px 0; }
ul { padding-left: 20px; line-height: 1.7; }
</style>
