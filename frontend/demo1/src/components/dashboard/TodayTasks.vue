<template>
<section class="study-panel task-panel">
  <div class="panel-head">
    <h2>今日待完成任务</h2>
    <a class="meeko-link" @click="emit('navigate', '/learning/tasks')">查看全部 →</a>
  </div>
  <div v-if="state === 'loading'" class="panel-status">正在加载今日任务...</div>
  <div v-else-if="state === 'error'" class="panel-status is-error">今日任务加载失败</div>
  <div v-else-if="todayTasks.length" class="dashboard-task-list">
    <div v-for="task in todayTasks" :key="task.key" class="dashboard-task">
      <span class="task-time">{{ task.time }}</span>
      <span class="task-name">{{ task.name }}</span>
      <span class="task-duration">{{ task.duration }} 分钟</span>
      <RecommendationEvidence :evidence="task.recommendationEvidence" />
    </div>
  </div>
  <div v-else class="panel-empty">
    暂无今日任务，先完成学情诊断生成个性化计划。
  </div>
</section>
</template>
<script setup>
// @ts-check
import RecommendationEvidence from '@/components/learning/RecommendationEvidence.vue'
defineProps({ todayTasks: { type: /** @type {import('vue').PropType<import('@/types/learning').DashboardTask[]>} */ (Array), required: true }, state: { type: String, default: '' } })
const emit = defineEmits(['navigate', 'primary'])
</script>
