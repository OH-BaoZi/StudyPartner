<template>
<section class="study-panel weak-panel">
  <div class="panel-head">
    <h2>当前薄弱项</h2>
    <a class="meeko-link" @click="emit('navigate', '/learning/wrong-questions')">去错题本 →</a>
  </div>
  <div v-if="masteryState === 'loading'" class="panel-status">正在加载薄弱项...</div>
  <div v-else-if="masteryState === 'error'" class="panel-status is-error">薄弱项加载失败</div>
  <template v-else-if="weakPoints.length">
    <p class="weak-description">已练知识点中掌握度低于 60% 的项目，最多显示 3 项。</p>
    <ul class="weak-list">
      <li v-for="point in weakPoints" :key="point.knowledgeId" class="weak-item">
        <div class="weak-item-head">
          <span class="weak-name">{{ point.name }}</span>
          <span class="weak-mastery">掌握度 <b>{{ point.masteryLevel }}%</b></span>
        </div>
        <p class="weak-evidence">
          已练 {{ point.attemptCount }} 题 ·
          <template v-if="point.correctCount != null">答对 {{ point.correctCount }} 题</template>
          <template v-else>答对数待补充</template>
        </p>
        <p v-if="point.isPreliminary" class="weak-sample-note">练习不足 5 题，仅供参考</p>
      </li>
    </ul>
  </template>
  <div v-else-if="assessedCount > 0" class="panel-empty">已练知识点暂无掌握度低于 60% 的项目，继续练习积累表现。</div>
  <div v-else class="panel-empty">完成诊断或练习后，这里会显示有答题依据的补强项。</div>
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
defineProps({
  weakPoints: { type: /** @type {import('vue').PropType<import('@/types/learning').WeakPoint[]>} */ (Array), required: true },
  recentProgress: { type: /** @type {import('vue').PropType<import('@/types/learning').RecentProgress>} */ (Object), required: true },
  assessedCount: { type: Number, default: 0 },
  masteryState: { type: String, default: '' },
  progressState: { type: String, default: '' }
})
const emit = defineEmits(['navigate', 'primary'])
</script>
