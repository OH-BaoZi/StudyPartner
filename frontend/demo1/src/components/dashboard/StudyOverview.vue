<template>
<div class="study-dashboard-head">
  <div>
    <span class="meeko-eyebrow">TODAY</span>
    <h1>今天学什么</h1>
    <p>{{ dashboardSummary }}</p>
  </div>
  <button class="meeko-btn" @click="emit('primary')">{{ primaryActionLabel }}</button>
</div>
</template>
<script setup>
// @ts-check
defineProps({ dashboardSummary: { type: String, default: '' }, primaryActionLabel: { type: String, default: '' } })
const emit = defineEmits(['navigate', 'primary'])
</script>
