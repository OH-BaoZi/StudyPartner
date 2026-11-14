<template>
  <section class="knowledge-expansion" aria-label="六维细分知识点">
    <div class="expansion-head">
      <h3>展开知识点</h3>
      <span>点击小点，查看对应优势与不足</span>
    </div>
    <div class="knowledge-branches">
      <section
        v-for="branch in branches"
        :key="branch.key"
        class="knowledge-branch"
        :class="{ active: selectedKey === branch.key }"
        :data-branch="branch.key"
        :style="{ '--ability-color': branch.color, '--ability-soft': branch.softColor }"
      >
        <button
          type="button"
          class="branch-head"
          :aria-pressed="selectedKey === branch.key && !selectedPointId"
          @click="emit('select', branch.key)"
        >
          <i class="branch-parent"></i><strong>{{ branch.label }}</strong
          ><span>{{ branch.points.length }} 个知识点</span>
        </button>
        <div class="branch-points">
          <button
            v-for="point in branch.points"
            :key="point.id"
            type="button"
            class="knowledge-point"
            :class="[
              point.state,
              { selected: selectedKey === branch.key && selectedPointId === point.id }
            ]"
            :data-knowledge-point="point.id"
            :title="point.description"
            :aria-pressed="selectedKey === branch.key && selectedPointId === point.id"
            :aria-label="`${branch.label}，${point.label}，${KNOWLEDGE_STATE_LABELS[point.state]}，查看分析`"
            @click="emit('select-point', { dimensionKey: branch.key, pointId: point.id })"
          >
            <i class="point-dot" aria-hidden="true"></i
            ><span class="point-label">{{ point.label }}</span>
            <small>{{ KNOWLEDGE_STATE_LABELS[point.state] }}</small>
          </button>
        </div>
      </section>
    </div>
    <p class="expansion-note">小点根据画像标签和最近 30 条学习记录标注。待评估表示暂无对应反馈。</p>
  </section>
</template>

<script setup>
import { KNOWLEDGE_STATE_LABELS } from '@/utils/abilityKnowledge'

defineProps({
  branches: {
    type: /** @type {import('vue').PropType<import('@/types/ability').AbilityKnowledgeBranch[]>} */ (
      Array
    ),
    required: true
  },
  selectedKey: { type: String, default: '' },
  selectedPointId: { type: String, default: '' }
})
const emit = defineEmits(['select', 'select-point'])
</script>

<style scoped lang="scss">
.knowledge-expansion {
  margin-top: 28px;
  padding-top: 24px;
  border-top: 1px solid var(--border-light);
}
.expansion-head {
  display: flex;
  justify-content: space-between;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 18px;
}
.expansion-head h3 {
  margin: 0;
  font-size: 16px;
  color: var(--text-1);
}
.expansion-head > span,
.expansion-note {
  font-size: 12px;
  color: var(--text-3);
}
.knowledge-branches {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}
.knowledge-branch {
  border: 1px solid var(--border-light);
  border-radius: 8px;
  min-width: 0;
  padding: 14px 10px;
}
.knowledge-branch.active {
  border-color: var(--ability-color);
}
button {
  font: inherit;
  cursor: pointer;
}
.branch-head {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  background: transparent;
  border: 0;
  padding: 2px 4px 14px;
  color: var(--ability-color);
  text-align: left;
}
.branch-head > span {
  font-size: 11px;
  color: var(--text-3);
  margin-left: auto;
}
.branch-head strong {
  font-size: 14px;
}
.branch-parent {
  width: 16px;
  height: 16px;
  border: 4px solid var(--ability-color);
  border-radius: 50%;
  background: var(--ability-soft);
  flex-shrink: 0;
}
.branch-points {
  position: relative;
  margin-left: 12px;
  padding-left: 10px;
  border-left: 1px solid var(--border-light);
}
.knowledge-point {
  position: relative;
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-height: 42px;
  text-align: left;
  border: 1px solid transparent;
  border-radius: 5px;
  background: transparent;
  color: var(--ability-color);
  padding: 8px 5px;
}
.knowledge-point::before {
  content: '';
  position: absolute;
  height: 1px;
  width: 11px;
  background: var(--border-light);
  left: -11px;
}
.knowledge-point.selected,
.knowledge-point:hover {
  border-color: var(--ability-color);
  background: var(--ability-soft);
}
.knowledge-point:focus-visible,
.branch-head:focus-visible {
  outline: 2px solid var(--ability-color);
  outline-offset: 2px;
}
.point-label {
  font-size: 12px;
  overflow-wrap: anywhere;
}
.point-dot {
  width: 9px;
  height: 9px;
  border: 1px solid var(--ability-color);
  border-radius: 50%;
  flex-shrink: 0;
}
.strength .point-dot {
  background: var(--ability-color);
}
.weakness .point-dot {
  border-style: dashed;
  border-width: 2px;
}
.mixed .point-dot {
  background: linear-gradient(90deg, var(--ability-color) 50%, transparent 50%);
}
.unknown .point-dot {
  border-color: #a8b0bc;
  background: #eef0f3;
}
.knowledge-point small {
  margin-left: auto;
  font-size: 10px;
  white-space: nowrap;
  color: var(--text-3);
}
.strength small,
.weakness small,
.mixed small {
  color: var(--ability-color);
}
.expansion-note {
  line-height: 1.8;
  margin: 16px 0 0;
}
@media (max-width: 560px) {
  .knowledge-branches {
    grid-template-columns: 1fr;
  }
  .point-label {
    font-size: 13px;
  }
}
</style>
