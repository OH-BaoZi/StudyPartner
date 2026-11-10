<template>
<section class="study-panel weak-panel">
  <div class="panel-head">
    <h2>当前薄弱项</h2>
    <a class="meeko-link" @click="emit('navigate', '/knowledge-graph')">查看图谱 →</a>
  </div>
  <div v-if="masteryState === 'loading'" class="panel-status">正在加载薄弱项...</div>
  <div v-else-if="masteryState === 'error'" class="panel-status is-error">薄弱项加载失败</div>
  <div v-else-if="weakPoints.length" class="weak-list">
    <span v-for="point in weakPoints" :key="point.knowledgeId">
      {{ point.name }} <b>{{ point.masteryLevel }}%</b>
    </span>
  </div>
  <div v-else class="panel-empty">完成诊断与练习后，这里会显示优先补强项。</div>
</section>

<section class="study-panel progress-panel">
  <div class="panel-head">
    <h2>最近学习进步</h2>
    <a class="meeko-link" @click="emit('navigate', '/learning/report')">学习报告 →</a>
  </div>
  <div v-if="progressState === 'loading'" class="panel-status">正在加载学习进步...</div>
  <div v-else-if="progressState === 'error'" class="panel-status is-error">学习进步加载失败</div>
  <template v-else>
    <strong class="progress-value">{{ recentProgress.value }}</strong>
    <p>{{ recentProgress.label }}</p>
  </template>
</section>
</template>
<script setup>
// @ts-check
defineProps({ weakPoints: { type: /** @type {import('vue').PropType<import('@/types/learning').WeakPoint[]>} */ (Array), required: true }, recentProgress: { type: /** @type {import('vue').PropType<import('@/types/learning').RecentProgress>} */ (Object), required: true }, masteryState: { type: String, default: '' }, progressState: { type: String, default: '' } })
const emit = defineEmits(['navigate', 'primary'])
</script>
