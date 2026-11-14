<template>
  <div class="personal-ability-graph">
    <div class="graph-toolbar" aria-label="图谱视图控制">
      <span class="graph-count">6 个维度 · {{ knowledgeCount }} 个知识点</span>
      <div class="graph-controls">
        <button
          type="button"
          aria-label="缩小图谱"
          :disabled="view.scale <= MIN_GRAPH_SCALE"
          @click="zoom(1 / 1.2)"
        >
          −
        </button>
        <output class="zoom-value" aria-label="当前缩放"
          >{{ Math.round(view.scale * 100) }}%</output
        >
        <button
          type="button"
          aria-label="放大图谱"
          :disabled="view.scale >= MAX_GRAPH_SCALE"
          @click="zoom(1.2)"
        >
          +
        </button>
        <button type="button" class="text-control" aria-label="查看完整图谱" @click="fitAll">
          全图
        </button>
        <button
          type="button"
          class="text-control"
          aria-label="聚焦当前维度或知识点"
          @click="focusSelection"
        >
          聚焦
        </button>
        <button type="button" class="text-control" aria-label="重置图谱布局" @click="resetLayout">
          重置
        </button>
      </div>
    </div>
    <div class="graph-viewport" :class="{ interacting }">
      <svg
        ref="svgRef"
        class="ability-svg"
        :viewBox="`0 0 ${size.width} ${size.height}`"
        role="group"
        tabindex="0"
        aria-label="可拖动和缩放的个人六维知识图谱"
        :aria-describedby="helpId"
        @pointerdown="onPointerDown($event)"
        @pointermove="onPointerMove"
        @pointerup="onPointerUp"
        @pointercancel="onPointerUp"
        @lostpointercapture="onPointerUp"
        @wheel.prevent="onWheel"
        @keydown="onKeydown"
      >
        <g class="graph-scene" :transform="`translate(${view.tx},${view.ty}) scale(${view.scale})`">
          <line
            v-for="edge in positionedEdges"
            :key="edge.id"
            :x1="edge.x1"
            :y1="edge.y1"
            :x2="edge.x2"
            :y2="edge.y2"
            class="ability-edge"
            :class="{ active: selectedKey === edge.dimensionKey, 'knowledge-edge': edge.knowledge }"
            :data-edge-source="edge.source"
            :data-edge-target="edge.target"
            :style="{ '--ability-color': edge.color }"
          />
          <g class="profile-center">
            <circle r="66" />
            <text y="-6" text-anchor="middle" class="center-title">个人画像</text>
            <text y="22" text-anchor="middle" class="center-caption">
              已评估 {{ assessedCount }}/6 维
            </text>
          </g>
          <g
            v-for="node in abilityNodes"
            :key="node.id"
            class="knowledge-branch"
            :data-branch="node.dimensionKey"
            :style="{ '--ability-color': node.color, '--ability-soft': node.softColor }"
          >
            <g
              class="ability-node"
              :class="{
                selected: selectedKey === node.dimensionKey,
                unknown: node.score == null,
                dragging: draggingNodeId === node.id
              }"
              :data-ability="node.dimensionKey"
              :transform="`translate(${node.x},${node.y})`"
              role="button"
              tabindex="0"
              :aria-pressed="selectedKey === node.dimensionKey && !selectedPointId"
              :aria-label="`${node.label}，${node.score == null ? '未评估' : node.score + '%'}，查看分析；可拖动`"
              @pointerdown.stop="onPointerDown($event, node.id)"
              @click.stop="chooseNode(node)"
              @keydown.enter.prevent.stop="chooseNode(node, true)"
              @keydown.space.prevent.stop="chooseNode(node, true)"
            >
              <title>
                {{ node.label }}：{{ node.score == null ? '未评估' : node.score + ' 分 / 100' }}
              </title>
              <circle class="node-hit" r="66" />
              <circle class="selection-ring" r="63" />
              <circle class="node-body" r="54" :fill="abilityNodeColor(node.score, node)" />
              <circle class="score-badge" r="39" />
              <text text-anchor="middle" y="-10" class="node-label">{{ node.label }}</text>
              <text text-anchor="middle" y="20" class="node-score">
                {{ node.score == null ? '待评估' : node.score + '%' }}
              </text>
            </g>
            <g
              v-for="point in pointsByDimension.get(node.dimensionKey) || []"
              :key="point.id"
              class="knowledge-node"
              :class="[
                point.state,
                { selected: selectedPointId === point.id, dragging: draggingNodeId === point.id }
              ]"
              :data-knowledge-point="point.id"
              :transform="`translate(${point.x},${point.y})`"
              role="button"
              tabindex="0"
              :aria-pressed="selectedPointId === point.id"
              :aria-label="`${node.label}，${point.label}，${KNOWLEDGE_STATE_LABELS[point.state]}，查看分析；可拖动`"
              @pointerdown.stop="onPointerDown($event, point.id)"
              @click.stop="chooseNode(point)"
              @keydown.enter.prevent.stop="chooseNode(point, true)"
              @keydown.space.prevent.stop="chooseNode(point, true)"
            >
              <title>
                {{ point.label }} · {{ KNOWLEDGE_STATE_LABELS[point.state] }}&#10;{{
                  point.description
                }}
              </title>
              <circle class="node-hit" r="38" />
              <rect
                class="node-hit"
                :x="
                  point.labelX -
                  (point.textAnchor === 'end'
                    ? point.label.length * 22 + 10
                    : point.textAnchor === 'middle'
                      ? (point.label.length * 22 + 10) / 2
                      : 0)
                "
                :y="point.labelY - 26"
                :width="point.label.length * 22 + 10"
                height="56"
                rx="5"
              />
              <circle class="point-selection-ring" r="23" />
              <circle class="point-body" r="13" />
              <path
                v-if="point.state === 'mixed'"
                class="point-half"
                d="M 0 -13 A 13 13 0 0 1 0 13 Z"
              />
              <text
                :x="point.labelX"
                :y="point.labelY"
                :text-anchor="point.textAnchor"
                class="point-label"
              >
                {{ point.label }}
              </text>
              <text
                :x="point.labelX"
                :y="point.labelY + 23"
                :text-anchor="point.textAnchor"
                class="point-state"
              >
                {{ KNOWLEDGE_STATE_LABELS[point.state] }}
              </text>
            </g>
          </g>
        </g>
      </svg>
      <p :id="helpId" class="graph-help">拖动画布或节点 · 滚轮 / 双指缩放 · 点击节点查看分析</p>
    </div>
    <div
      class="shade-legend"
      :aria-label="`${legendDimension?.label || ''}颜色由浅到深对应 0% 到 100%`"
    >
      <span class="legend-dimension" :style="{ color: legendDimension?.color }">{{
        legendDimension?.label
      }}</span>
      <span>0%</span><i class="shade-scale" :style="legendStyle"></i><span>100%</span>
      <span class="unknown-key"><i class="unknown-swatch"></i>未评估</span>
    </div>
    <div class="dimension-tabs" aria-label="选择并聚焦能力维度">
      <button
        v-for="branch in branches"
        :key="branch.key"
        type="button"
        :data-dimension="branch.key"
        :style="{ '--ability-color': branch.color, '--ability-soft': branch.softColor }"
        :aria-pressed="selectedKey === branch.key"
        :class="{ active: selectedKey === branch.key }"
        @click="chooseDimension(branch.key)"
      >
        {{ branch.label }} <b>{{ branch.score == null ? '—' : branch.score + '%' }}</b>
      </button>
    </div>
    <p class="graph-caption">点击维度按钮聚焦小点；大点深浅对应画像分数，小点状态来自个人反馈。</p>
  </div>
</template>

<script setup>
import { computed, ref, useId } from 'vue'
import { abilityNodeColor } from '@/utils/abilityProfile'
import { KNOWLEDGE_STATE_LABELS } from '@/utils/abilityKnowledge'
import { MIN_GRAPH_SCALE, MAX_GRAPH_SCALE, fitGraphView } from '@/utils/abilityGraph'
import { useAbilityGraph } from '@/composables/useAbilityGraph'

const props = defineProps({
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
const helpId = useId()
const svgRef = ref(null)
const {
  nodes,
  edges,
  view,
  size,
  interacting,
  draggingNodeId,
  fitAll,
  focusBranch,
  resetLayout,
  onPointerDown,
  onPointerMove,
  onPointerUp,
  onWheel,
  onKeydown,
  allowClick,
  zoom
} = useAbilityGraph(
  svgRef,
  () => props.branches,
  () => props.selectedKey
)
const abilityNodes = computed(() => nodes.value.filter((node) => node.kind === 'ability'))
const knowledgeCount = computed(
  () => nodes.value.filter((node) => node.kind === 'knowledge').length
)
const assessedCount = computed(() => props.branches.filter((branch) => branch.score != null).length)
const pointsByDimension = computed(
  () =>
    new Map(
      props.branches.map((branch) => [
        branch.key,
        nodes.value.filter((node) => node.kind === 'knowledge' && node.dimensionKey === branch.key)
      ])
    )
)
const positionedEdges = computed(() => {
  const byId = new Map(nodes.value.map((node) => [node.id, node]))
  return edges.value.flatMap((edge) => {
    const a = byId.get(edge.source),
      b = byId.get(edge.target)
    return a && b
      ? [
          {
            ...edge,
            x1: a.x,
            y1: a.y,
            x2: b.x,
            y2: b.y,
            color: b.color,
            knowledge: b.kind === 'knowledge'
          }
        ]
      : []
  })
})
const legendDimension = computed(
  () => props.branches.find((branch) => branch.key === props.selectedKey) || props.branches[0]
)
const legendStyle = computed(() =>
  legendDimension.value
    ? {
        background: `linear-gradient(90deg, ${abilityNodeColor(0, legendDimension.value)}, ${abilityNodeColor(100, legendDimension.value)})`
      }
    : {}
)
function chooseNode(node, keyboard = false) {
  if (!keyboard && !allowClick()) return
  if (node.kind === 'ability') emit('select', node.dimensionKey)
  else emit('select-point', { dimensionKey: node.dimensionKey, pointId: node.id })
}
function chooseDimension(key) {
  emit('select', key, { revealDetail: false })
  focusBranch(key)
}
function focusSelection() {
  const point = nodes.value.find((node) => node.id === props.selectedPointId)
  if (!point) return focusBranch(props.selectedKey)
  view.value = fitGraphView([point], size.value, 1)
}
defineExpose({ focusSelection })
</script>

<style scoped lang="scss">
.graph-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  margin: 20px 0 12px;
}
.graph-count {
  color: var(--text-3);
  font-size: 12px;
}
.graph-controls {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
}
.graph-controls button {
  min-width: 34px;
  min-height: 36px;
  border: 1px solid var(--border-light);
  border-radius: 5px;
  background: var(--bg-card, #fff);
  color: var(--text-2);
  cursor: pointer;
  font: inherit;
  font-size: 18px;
}
.graph-controls .text-control {
  padding: 0 10px;
  font-size: 12px;
}
.graph-controls button:hover {
  border-color: var(--text-3);
}
.graph-controls button:disabled {
  opacity: 0.4;
  cursor: default;
}
.zoom-value {
  min-width: 42px;
  text-align: center;
  color: var(--text-3);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}
.graph-viewport {
  position: relative;
  overflow: hidden;
  border: 1px solid var(--border-light);
  border-radius: 8px;
  background: radial-gradient(circle, #d9dee7 1px, transparent 1px) 0 0 / 22px 22px
    var(--bg-page, #f8fafc);
}
.ability-svg {
  display: block;
  width: 100%;
  height: 620px;
  cursor: grab;
  user-select: none;
  touch-action: none;
}
.graph-viewport.interacting .ability-svg,
.graph-viewport.interacting .ability-node,
.graph-viewport.interacting .knowledge-node {
  cursor: grabbing;
}
.graph-help {
  margin: 0;
  border-top: 1px solid var(--border-light);
  padding: 12px;
  background: color-mix(in srgb, var(--bg-card, #fff) 92%, transparent);
  text-align: center;
  pointer-events: none;
  color: var(--text-3);
  font-size: 11px;
  line-height: 1.6;
}
.ability-edge {
  stroke: var(--ability-color);
  stroke-width: 1.5;
  opacity: 0.25;
}
.ability-edge.active {
  opacity: 0.7;
  stroke-width: 2;
}
.knowledge-edge {
  stroke-width: 1.2;
}
.profile-center circle {
  fill: var(--bg-card, #fff);
  stroke: var(--border-light);
  stroke-width: 2;
}
.center-title {
  fill: var(--text-1);
  font-size: 24px;
  font-weight: 700;
}
.center-caption {
  fill: var(--text-3);
  font-size: 17px;
}
.ability-node,
.knowledge-node {
  cursor: grab;
  outline: none;
}
.node-hit {
  fill: transparent;
  stroke: none;
}
.node-body {
  stroke: var(--ability-color);
  stroke-width: 1.5;
  transition: fill 0.35s;
}
.unknown .node-body {
  stroke: #a8b0bc;
  stroke-dasharray: 5 5;
}
.score-badge {
  fill: #fff;
}
.selection-ring,
.point-selection-ring {
  fill: none;
  stroke: transparent;
  stroke-width: 2.5;
}
.selected > .selection-ring,
.selected > .point-selection-ring,
.ability-node:focus-visible > .selection-ring,
.ability-node:hover > .selection-ring,
.knowledge-node:focus-visible > .point-selection-ring,
.knowledge-node:hover > .point-selection-ring {
  stroke: var(--ability-color);
}
.node-label {
  fill: var(--ability-color);
  font-size: 25px;
  font-weight: 700;
  pointer-events: none;
}
.node-score {
  fill: var(--ability-color);
  font-size: 23px;
  font-weight: 700;
  pointer-events: none;
  font-variant-numeric: tabular-nums;
}
.unknown .node-score {
  fill: #64748b;
  font-size: 18px;
}
.point-body {
  fill: var(--ability-soft);
  stroke: var(--ability-color);
  stroke-width: 2;
}
.strength .point-body,
.point-half {
  fill: var(--ability-color);
}
.weakness .point-body {
  stroke-dasharray: 4 3;
  stroke-width: 2.5;
}
.unknown .point-body {
  fill: #eef0f3;
  stroke: #a8b0bc;
  stroke-dasharray: 3 3;
}
.point-label {
  fill: var(--ability-color);
  font-size: 22px;
  font-weight: 600;
}
.point-state {
  fill: var(--ability-color);
  font-size: 16px;
}
.unknown .point-state {
  fill: #64748b;
}
.point-label,
.point-state {
  pointer-events: none;
  paint-order: stroke fill;
  stroke: var(--bg-page, #f8fafc);
  stroke-width: 7px;
  stroke-linejoin: round;
}
.shade-legend {
  display: flex;
  justify-content: center;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin: 18px 0;
  color: var(--text-3);
  font-size: 12px;
}
.shade-legend > span {
  white-space: nowrap;
}
.shade-scale {
  width: 100px;
  height: 9px;
  border-radius: 9px;
}
.unknown-key {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.unknown-swatch {
  width: 12px;
  height: 12px;
  margin-left: 8px;
  border: 1px dashed #a8b0bc;
  border-radius: 50%;
  background: #eef0f3;
}
.dimension-tabs {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}
.dimension-tabs button {
  min-height: 44px;
  padding: 10px 4px;
  border: 1px solid color-mix(in srgb, var(--ability-color) 22%, var(--ability-soft));
  border-radius: 6px;
  background: var(--ability-soft);
  color: var(--ability-color);
  cursor: pointer;
  font: inherit;
  font-size: 13px;
}
.dimension-tabs button.active,
.dimension-tabs button:hover {
  border-color: var(--ability-color);
}
.dimension-tabs b {
  margin-left: 4px;
  font-variant-numeric: tabular-nums;
}
.graph-controls button:focus-visible,
.dimension-tabs button:focus-visible,
.ability-svg:focus-visible {
  outline: 2px solid var(--ability-color, #2557e0);
  outline-offset: 2px;
}
.graph-caption {
  margin: 14px 0 0;
  text-align: center;
  color: var(--text-3);
  font-size: 12px;
  line-height: 1.8;
}
@media (max-width: 560px) {
  .ability-svg {
    height: 500px;
  }
  .graph-toolbar {
    gap: 8px;
  }
  .graph-controls {
    gap: 3px;
  }
  .graph-controls button {
    min-height: 40px;
    min-width: 30px;
  }
  .graph-controls .text-control {
    padding: 0 8px;
  }
  .zoom-value {
    min-width: 34px;
    font-size: 11px;
  }
  .graph-help {
    padding: 8px;
    font-size: 10px;
  }
  .dimension-tabs button {
    font-size: 12px;
  }
}
@media (prefers-reduced-motion: reduce) {
  .node-body {
    transition: none;
  }
}
</style>
