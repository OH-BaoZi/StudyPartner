<template>
  <figure class="ability-comparison" aria-labelledby="ability-comparison-title">
    <figcaption class="comparison-heading">
      <div>
        <h3 id="ability-comparison-title">六项能力对比</h3>
        <p>同一时间点<span v-if="recordedAt"> · {{ recordedAt }}</span><span v-if="sourceLabel"> · {{ sourceLabel }}</span></p>
      </div>
      <span class="comparison-scale">满分 100 分</span>
    </figcaption>

    <template v-if="hasScores">
      <div class="comparison-plot">
        <div class="comparison-grid" aria-hidden="true">
          <i v-for="tick in ticks" :key="tick" :style="{ left: tick + '%' }"></i>
        </div>
        <ul class="comparison-bars" aria-label="同一份学情记录的六项能力分数">
          <li v-for="item in chartItems" :key="item.key" class="comparison-row">
            <span class="comparison-label">{{ item.label }}</span>
            <div class="comparison-track" aria-hidden="true">
              <div
                v-if="item.score != null"
                class="comparison-bar"
                :style="{ width: item.score + '%', '--ability-color': item.color }"
              ></div>
              <span v-else class="comparison-missing">暂无分数</span>
            </div>
            <span class="comparison-value" :class="{ missing: item.score == null }" :style="{ color: item.score == null ? undefined : item.color }">
              {{ item.score == null ? '未记录' : item.score + ' 分' }}
            </span>
          </li>
        </ul>
      </div>
      <div class="comparison-axis" aria-hidden="true">
        <span v-for="tick in ticks" :key="tick">{{ tick }}</span>
      </div>
    </template>
    <p v-else class="comparison-empty">这条学情记录暂无能力分数，请选择其他时间或完成新的学情诊断。</p>
  </figure>
</template>

<script setup>
// @ts-check
import { computed } from 'vue'

/** @typedef {{ key: string, label: string, score?: number | null, color: string }} AbilityScore */
const props = defineProps({
  dimensions: { type: /** @type {import('vue').PropType<AbilityScore[]>} */ (Array), default: () => [] },
  recordedAt: { type: String, default: '' },
  sourceLabel: { type: String, default: '' }
})
const ticks = [0, 25, 50, 75, 100]
const chartItems = computed(() => props.dimensions.map(item => ({
  ...item,
  score: item.score != null && Number.isFinite(item.score) && item.score >= 0 && item.score <= 100 ? item.score : null
})))
const hasScores = computed(() => chartItems.value.some(item => item.score != null))
</script>

<style scoped lang="scss">
.ability-comparison {
  --ability-label-width: 40px;
  --ability-value-width: 56px;
  --ability-gap: 16px;
  margin: 0;
}

.comparison-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 24px;

  h3 {
    margin: 0 0 6px;
    color: var(--text-1);
    font-size: 14px;
    font-weight: var(--fw-bold);
  }

  p {
    margin: 0;
    color: var(--text-3);
    font-size: 12px;
    line-height: 1.6;
  }
}

.comparison-scale {
  padding: 4px 8px;
  border-radius: 4px;
  background: var(--bg-soft);
  color: var(--text-3);
  font-size: 12px;
  white-space: nowrap;
}

.comparison-plot {
  position: relative;
}

.comparison-grid {
  position: absolute;
  inset: 0 calc(var(--ability-value-width) + var(--ability-gap)) 0 calc(var(--ability-label-width) + var(--ability-gap));
  pointer-events: none;

  i {
    position: absolute;
    top: 0;
    bottom: 0;
    border-left: 1px solid var(--border-light);
  }
}

.comparison-bars {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.comparison-row {
  display: grid;
  grid-template-columns: var(--ability-label-width) minmax(0, 1fr) var(--ability-value-width);
  align-items: center;
  gap: var(--ability-gap);
  min-height: 28px;
}

.comparison-label,
.comparison-value {
  font-size: 13px;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.comparison-label {
  color: var(--text-2);
}

.comparison-value {
  text-align: right;
  font-weight: var(--fw-bold);

  &.missing {
    color: var(--text-3);
    font-size: 12px;
    font-weight: normal;
  }
}

.comparison-track {
  display: flex;
  align-items: center;
  min-width: 0;
  height: 28px;
}

.comparison-bar {
  height: 20px;
  border-radius: 0 4px 4px 0;
  background: color-mix(in srgb, var(--ability-color) 75%, white);
}

.comparison-missing {
  padding-left: 8px;
  color: var(--text-3);
  font-size: 11px;
}

.comparison-axis {
  display: flex;
  justify-content: space-between;
  margin: 10px calc(var(--ability-value-width) + var(--ability-gap)) 0 calc(var(--ability-label-width) + var(--ability-gap));
  color: var(--text-3);
  font-size: 11px;
  font-variant-numeric: tabular-nums;

  span {
    width: 0;
    display: flex;
    justify-content: center;
  }
}

.comparison-empty {
  margin: 0;
  padding: 12px 0;
  color: var(--text-3);
  font-size: 13px;
  line-height: 1.7;
}

@media (max-width: 600px) {
  .ability-comparison {
    --ability-label-width: 28px;
    --ability-value-width: 44px;
    --ability-gap: 10px;
  }

  .comparison-heading {
    margin-bottom: 18px;
  }

  .comparison-value {
    font-size: 12px;
  }
}
</style>
