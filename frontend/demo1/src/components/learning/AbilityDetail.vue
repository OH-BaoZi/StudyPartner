<template>
  <section
    class="ability-detail"
    :data-selected-ability="branch.key"
    :style="{ '--ability-color': branch.color, '--ability-soft': branch.softColor }"
  >
    <div class="detail-heading">
      <span class="meeko-eyebrow">ABILITY DETAIL</span>
      <button
        v-if="selectedPoint"
        type="button"
        class="back-to-dimension"
        @click="emit('show-dimension')"
      >
        查看{{ branch.label }}全貌
      </button>
    </div>
    <h2>
      {{ selectedPoint ? branch.label + ' · ' + selectedPoint.label : branch.label + '分析' }}
    </h2>
    <p v-if="recordsState === 'loading'" class="evidence-status" role="status">正在同步练习反馈…</p>
    <p v-else-if="recordsState === 'error'" class="evidence-status is-error" role="alert">
      练习反馈同步失败，当前仅展示已读取的依据。
    </p>

    <section class="insight-section strengths">
      <h3><span class="insight-mark">+</span>优势</h3>
      <ul v-if="strengths.length" class="insight-list">
        <li v-for="(item, index) in strengths" :key="`${item.pointId}-${index}`">
          <button
            v-if="!selectedPoint"
            type="button"
            class="insight-point"
            @click="emit('select-point', item.pointId)"
          >
            {{ item.pointLabel }}
          </button>
          <p>{{ item.text }}</p>
          <small
            >{{ item.source
            }}{{ item.recordedAt ? ' · ' + formatDate(item.recordedAt) : '' }}</small
          >
        </li>
      </ul>
      <p v-else class="insight-empty">
        {{ selectedPoint ? '该知识点暂无明确的优势反馈。' : '暂未记录这一维度的具体优势。' }}
      </p>
    </section>

    <section class="insight-section weaknesses">
      <h3><span class="insight-mark">!</span>待加强</h3>
      <ul v-if="weaknesses.length" class="insight-list">
        <li v-for="(item, index) in weaknesses" :key="`${item.pointId}-${index}`">
          <button
            v-if="!selectedPoint"
            type="button"
            class="insight-point"
            @click="emit('select-point', item.pointId)"
          >
            {{ item.pointLabel }}
          </button>
          <p>{{ item.text }}</p>
          <small
            >{{ item.source
            }}{{ item.recordedAt ? ' · ' + formatDate(item.recordedAt) : '' }}</small
          >
        </li>
      </ul>
      <p v-else class="insight-empty">
        {{ selectedPoint ? '该知识点暂无明确的薄弱项反馈。' : '暂未记录这一维度的具体不足。' }}
      </p>
    </section>
    <p v-if="selectedPoint?.state === 'mixed'" class="mixed-note">
      现有记录同时包含优势和不足，可对照上面的来源、时间核对具体表现。
    </p>
    <p v-if="!strengths.length && !weaknesses.length" class="unknown-note">
      完成相关诊断或练习后，这里会根据实际反馈更新。
    </p>
  </section>
</template>

<script setup>
import { computed } from 'vue'
import { pointEvidence } from '@/utils/abilityKnowledge'

const props = defineProps({
  branch: {
    type: /** @type {import('vue').PropType<import('@/types/ability').AbilityKnowledgeBranch>} */ (
      Object
    ),
    required: true
  },
  selectedPointId: { type: String, default: '' },
  recordsState: { type: String, default: 'idle' }
})
const emit = defineEmits(['show-dimension', 'select-point'])
const selectedPoint = computed(() =>
  props.branch.points.find((point) => point.id === props.selectedPointId)
)
const points = computed(() => (selectedPoint.value ? [selectedPoint.value] : props.branch.points))
const strengths = computed(() => pointEvidence(points.value, 'strength'))
const weaknesses = computed(() => pointEvidence(points.value, 'weakness'))
function formatDate(value) {
  return String(value).replace('T', ' ').slice(0, 16)
}
</script>

<style scoped lang="scss">
.detail-heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.back-to-dimension,
.insight-point {
  border: 0;
  background: transparent;
  padding: 0;
  color: var(--ability-color);
  cursor: pointer;
  font: inherit;
  text-align: left;
}
.back-to-dimension {
  font-size: 12px;
}
h2 {
  font-size: 21px;
  margin: 18px 0 12px;
  color: var(--ability-color);
  line-height: 1.6;
}
.insight-section {
  margin-top: 24px;
}
h3 {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--ability-color);
  font-size: 14px;
  margin: 0 0 14px;
}
.insight-mark {
  display: inline-grid;
  place-items: center;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: var(--ability-soft);
  border: 1px solid var(--ability-color);
}
.weaknesses .insight-mark {
  border-style: dashed;
}
.insight-list {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 18px;
}
.insight-list li {
  padding-left: 12px;
  border-left: 2px solid var(--ability-color);
}
.weaknesses .insight-list li {
  border-left-style: dashed;
}
.insight-point {
  font-size: 13px;
  font-weight: 600;
  line-height: 1.6;
}
.insight-list p {
  font-size: 13px;
  color: var(--text-2);
  line-height: 1.8;
  margin: 6px 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.insight-list small {
  color: var(--text-3);
  font-size: 11px;
  line-height: 1.8;
}
.insight-empty,
.unknown-note,
.mixed-note,
.evidence-status {
  font-size: 12px;
  line-height: 1.9;
  color: var(--text-3);
}
.unknown-note,
.mixed-note {
  padding: 12px;
  border-radius: 6px;
  background: var(--ability-soft);
  margin-top: 24px;
}
.is-error {
  color: #c62d42;
}
button:focus-visible {
  outline: 2px solid var(--ability-color);
  outline-offset: 3px;
}
</style>
