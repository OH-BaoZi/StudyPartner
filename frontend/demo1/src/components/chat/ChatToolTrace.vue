<template>
<div v-if="steps && steps.length" class="agent-trace">
  <div class="agent-trace-title">
    <span class="agent-dot"></span>
    本次学习操作
  </div>
  <div
    v-for="(step, si) in steps"
    :key="si"
    class="agent-step"
    :class="{ failed: step.success === false }"
  >
    <span class="step-index">{{ si + 1 }}</span>
    <span class="step-label">{{ step.label || step.tool }}</span>
    <span class="step-cost">{{ step.costMs }}ms</span>
    <div v-if="step.detail" class="step-detail">
      {{ stepDetailText(step.detail) }}
    </div>
  </div>
</div>
</template>

<script setup>
// @ts-check
import { stepDetailText } from '@/utils/chatPresentation'
defineProps({ steps: { type: /** @type {import('vue').PropType<import('@/types/learning').ToolTrace[]>} */ (Array), default: () => [] } })
</script>
