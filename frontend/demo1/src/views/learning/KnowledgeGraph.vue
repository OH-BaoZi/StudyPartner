<template>
  <div class="kg-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">KNOWLEDGE GRAPH</span>
        <h1>知识图谱</h1>
        <p>知识点依赖关系与个人掌握度总览</p>
      </div>

      <!-- 工具栏 -->
      <div class="toolbar animate-fade-up">
        <div class="type-filters">
          <button
            v-for="t in typeOptions"
            :key="t.value"
            class="meeko-pill"
            :class="{ active: activeType === t.value }"
            @click="activeType = t.value"
          >
            {{ t.label }}
          </button>
        </div>
        <el-input v-model="searchText" placeholder="搜索知识点..." class="meeko-input" clearable />
        <button class="meeko-btn sync-btn" @click="runAiSync" :disabled="syncing">
          {{ syncing ? 'AI 同步中...' : 'AI 同步图谱 →' }}
        </button>
      </div>

      <!-- 统计 -->
      <div class="stats-row animate-fade-up" v-if="stats">
        <div class="stat">
          <span class="stat-label">知识点</span
          ><span class="stat-value">{{ stats.totalNodes }}</span>
        </div>
        <div class="stat">
          <span class="stat-label">关系边</span
          ><span class="stat-value">{{ stats.totalEdges }}</span>
        </div>
        <div class="stat" v-if="stats.practicedNodes != null">
          <span class="stat-label">已练习</span
          ><span class="stat-value">{{ stats.practicedNodes }}</span>
        </div>
        <div class="stat" v-if="stats.avgMastery != null">
          <span class="stat-label">平均掌握</span
          ><span class="stat-value">{{ stats.avgMastery }}%</span>
        </div>
        <div class="stat" v-if="stats.weakNodes != null">
          <span class="stat-label">薄弱点</span
          ><span class="stat-value">{{ stats.weakNodes }}</span>
        </div>
      </div>

      <!-- 主区域 -->
      <div class="main-area animate-fade-up" v-loading="loading">
        <!-- 图 -->
        <div class="graph-panel" v-show="!loading && simNodes.length">
          <svg
            ref="svgRef"
            class="kg-svg"
            viewBox="0 0 1000 700"
            @wheel.prevent="onWheel"
            @mousedown="onCanvasMouseDown"
          >
            <g :transform="`translate(${view.tx},${view.ty}) scale(${view.scale})`">
              <!-- 边 -->
              <line
                v-for="e in simEdges"
                :key="e.key"
                :x1="nodePos(e.source, 'x')"
                :y1="nodePos(e.source, 'y')"
                :x2="nodePos(e.target, 'x')"
                :y2="nodePos(e.target, 'y')"
                :class="['kg-edge', { dim: isDimmed(e.source, e.target), hot: isHotEdge(e) }]"
                :stroke-dasharray="e.relation === 'RELATED' ? '4 4' : 'none'"
              />
              <!-- 节点 -->
              <g
                v-for="n in simNodes"
                :key="n.id"
                class="kg-node"
                :class="{
                  dim: isDimmed(n.id, null),
                  selected: selectedId === n.id,
                  matched: searchMatched(n)
                }"
                :transform="`translate(${n.x},${n.y})`"
                @mousedown.stop="onNodeMouseDown($event, n)"
                @mouseenter="hoverId = n.id"
                @mouseleave="hoverId = null"
                @click.stop="selectNode(n)"
              >
                <title>{{ n.name }} · 掌握度：{{ n.mastery != null ? n.mastery + '%' : '未练习' }}</title>
                <circle
                  v-if="n.mastery != null && n.mastery < 60"
                  class="kg-weak-ring"
                  :r="n.radius + 4"
                  fill="none"
                  stroke="#f07a00"
                  stroke-width="1.5"
                  stroke-dasharray="4 3"
                  pointer-events="none"
                />
                <circle
                  class="kg-node-body"
                  :r="n.radius"
                  :fill="nodeColor(n)"
                  :stroke="nodeColor(n)"
                  :stroke-width="selectedId === n.id || hoverId === n.id ? 2.5 : 1.5"
                />
                <text :y="n.radius + 14" text-anchor="middle" class="kg-label">{{ n.name }}</text>
              </g>
            </g>
          </svg>

          <!-- 图例 -->
          <div class="legend">
            <span class="legend-item"><i class="dot dot-grammar"></i>语法</span>
            <span class="legend-item"><i class="dot dot-vocab"></i>词汇</span>
            <span class="legend-item"><i class="dot dot-skill"></i>技巧</span>
            <span class="legend-item"><i class="dot dot-strategy"></i>策略</span>
            <span class="legend-sep"></span>
            <span class="legend-item">掌握度见节点详情</span>
            <span class="legend-item"><i class="dot dot-weak"></i>虚线=薄弱(&lt;60)</span>
            <span class="legend-item">拖拽节点 · 滚轮缩放 · 点击详情</span>
          </div>
        </div>

        <!-- 空状态 -->
        <div class="graph-panel empty" v-if="!loading && !simNodes.length">
          <p class="empty-title">图谱还是空的</p>
          <p class="empty-hint">点击右上角「AI 同步图谱」，AI 将从题库中自动抽取知识点并建立关系</p>
          <button class="meeko-btn" @click="runAiSync" :disabled="syncing">
            {{ syncing ? 'AI 同步中...' : 'AI 同步图谱 →' }}
          </button>
        </div>

        <!-- 详情面板 -->
        <aside class="detail-panel" v-if="selected">
          <div class="detail-head">
            <span class="meeko-eyebrow">{{ typeLabel(selected.type) }}</span>
            <a class="close-link meeko-link" @click="selectedId = null">关闭 ×</a>
          </div>
          <h3 class="detail-title">{{ selected.name }}</h3>

          <div class="detail-stats">
            <div class="stat">
              <span class="stat-label">难度</span
              ><span class="stat-value">{{ selected.difficulty || '-' }}/5</span>
            </div>
            <div class="stat">
              <span class="stat-label">掌握度</span
              ><span class="stat-value">{{
                selected.mastery != null ? selected.mastery + '%' : '未练习'
              }}</span>
            </div>
          </div>

          <p class="detail-desc">{{ selected.description || '暂无描述' }}</p>

          <!-- 关联错题：本节点下的未解决错题（与错题本同源） -->
          <div class="detail-list" v-if="nodeWrongQuestions.length">
            <span class="meeko-eyebrow">WRONG QUESTIONS</span>
            <div class="wrong-list">
              <div v-for="wq in nodeWrongQuestions" :key="wq.id" class="wrong-item">
                <div class="wrong-stem">{{ wq.stem }}</div>
                <div class="wrong-meta">
                  <span>错 {{ wq.wrongCount }} 次</span>
                  <router-link to="/learning/wrong-questions" class="meeko-link"
                    >去错题本 →</router-link
                  >
                </div>
              </div>
            </div>
          </div>

          <div class="detail-list" v-if="neighbors(selected.id).pres.length">
            <span class="meeko-eyebrow">PREREQUISITES</span>
            <div class="chip-row">
              <a
                v-for="p in neighbors(selected.id).pres"
                :key="p"
                class="meeko-link chip"
                @click="jumpTo(p)"
                >{{ nodeName(p) }}</a
              >
            </div>
          </div>

          <div class="detail-list" v-if="neighbors(selected.id).sucs.length">
            <span class="meeko-eyebrow">SUCCESSORS</span>
            <div class="chip-row">
              <a
                v-for="s in neighbors(selected.id).sucs"
                :key="s"
                class="meeko-link chip"
                @click="jumpTo(s)"
                >{{ nodeName(s) }}</a
              >
            </div>
          </div>

          <button
            class="meeko-btn path-btn"
            @click="recommendPath(selected.name)"
            :disabled="recommending"
          >
            {{ recommending ? '生成中...' : '以此为薄弱点推荐路径 →' }}
          </button>

          <div class="path-result" v-if="pathResult">
            <span class="meeko-eyebrow">LEARNING PATH</span>
            <p class="path-summary">{{ pathResult.summary }}</p>
            <ol class="path-steps">
              <li v-for="s in pathResult.steps" :key="s.step">
                <span class="step-num">{{ s.step }}</span>
                <span class="step-name">{{ s.knowledgeName }}</span>
                <span class="step-reason">难度 {{ s.difficulty || '-' }}</span>
              </li>
            </ol>
          </div>
        </aside>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { kgAPI } from '@/api/modules/knowledgeGraph'
import { wrongQuestionsAPI } from '@/api/modules/wrongQuestions'
import { useStudentStore } from '@/stores/modules/student'
import { ElMessage } from 'element-plus'

const userStore = useStudentStore()

const loading = ref(false)
const syncing = ref(false)
const recommending = ref(false)
const svgRef = ref(null)

const stats = ref(null)
const simNodes = ref([])
const simEdges = ref([])
const selectedId = ref(null)
const hoverId = ref(null)
const searchText = ref('')
const activeType = ref('ALL')
const pathResult = ref(null)

const view = ref({ tx: 0, ty: 0, scale: 1 })

const typeOptions = [
  { label: '全部', value: 'ALL' },
  { label: '语法', value: 'GRAMMAR' },
  { label: '词汇', value: 'VOCABULARY' },
  { label: '技巧', value: 'SKILL' },
  { label: '策略', value: 'STRATEGY' }
]

// 节点按类别填满实色，薄弱点用外侧虚线标识。
const TYPE_COLORS = {
  GRAMMAR: '#d90429',
  VOCABULARY: '#0e9384',
  SKILL: '#2557e0',
  STRATEGY: '#f07a00'
}
const TYPE_ORDER = ['GRAMMAR', 'VOCABULARY', 'SKILL', 'STRATEGY']
const W = 1000,
  H = 700

const selected = computed(() => simNodes.value.find((n) => n.id === selectedId.value) || null)

onMounted(() => {
  loadGraph()
  window.addEventListener('mousemove', onGlobalMouseMove)
  window.addEventListener('mouseup', onGlobalMouseUp)
})
onUnmounted(() => {
  stopSimulation()
  window.removeEventListener('mousemove', onGlobalMouseMove)
  window.removeEventListener('mouseup', onGlobalMouseUp)
})

async function loadGraph() {
  loading.value = true
  try {
    const data = await kgAPI.getVisualization(userStore.getUserId)
    stats.value = data.stats || null
    buildSimulation(data.nodes || [], data.edges || [])
  } catch (e) {
    console.error('加载图谱失败:', e)
  } finally {
    loading.value = false
  }
}

function buildSimulation(nodes, rawEdges) {
  stopSimulation()
  selectedId.value = null
  hoverId.value = null
  pathResult.value = null

  // 边去重（RELATED 双向存储）+ 过滤引用不存在节点的边
  const idSet = new Set(nodes.map((n) => n.id))
  const seen = new Set()
  const edges = []
  for (const e of rawEdges) {
    if (!idSet.has(e.source) || !idSet.has(e.target)) continue
    if (e.source === e.target) continue
    const key = e.source < e.target ? `${e.source}|${e.target}` : `${e.target}|${e.source}`
    if (seen.has(key)) continue
    seen.add(key)
    edges.push({ ...e, key })
  }

  // 初始布局：按类型分四象限散布
  simNodes.value = nodes.map((n, i) => {
    const tIdx = Math.max(0, TYPE_ORDER.indexOf(n.type))
    const cx = tIdx % 2 === 0 ? W * 0.28 : W * 0.72
    const cy = tIdx < 2 ? H * 0.28 : H * 0.72
    const angle = (i / Math.max(1, nodes.length)) * Math.PI * 2
    const dist = 60 + (i % 7) * 28
    return {
      ...n,
      radius: Math.max(
        10,
        Math.min(
          26,
          14 +
            (n.difficulty || 3) * 2 +
            (n.mastery != null ? Math.max(0, (100 - n.mastery) / 20) : 0)
        )
      ),
      x: cx + Math.cos(angle) * dist,
      y: cy + Math.sin(angle) * dist,
      vx: 0,
      vy: 0,
      fixed: false
    }
  })
  simEdges.value = edges
  startSimulation()
}

let rafId = null
let tickCount = 0

function startSimulation() {
  tickCount = 0
  if (rafId) cancelAnimationFrame(rafId)
  rafId = requestAnimationFrame(tick)
}

function stopSimulation() {
  if (rafId) cancelAnimationFrame(rafId)
  rafId = null
}

function tick() {
  const nodes = simNodes.value
  const edges = simEdges.value
  if (!nodes.length) return

  // 斥力
  for (let i = 0; i < nodes.length; i++) {
    for (let j = i + 1; j < nodes.length; j++) {
      const a = nodes[i],
        b = nodes[j]
      let dx = a.x - b.x,
        dy = a.y - b.y
      let d2 = dx * dx + dy * dy
      if (d2 < 1) {
        dx = Math.random()
        dy = Math.random()
        d2 = 1
      }
      const f = 24000 / d2
      const d = Math.sqrt(d2)
      const fx = (dx / d) * f,
        fy = (dy / d) * f
      a.vx += fx
      a.vy += fy
      b.vx -= fx
      b.vy -= fy
    }
  }
  // 弹簧力
  const idMap = new Map(nodes.map((n) => [n.id, n]))
  for (const e of edges) {
    const a = idMap.get(e.source),
      b = idMap.get(e.target)
    if (!a || !b) continue
    const dx = b.x - a.x,
      dy = b.y - a.y
    const d = Math.max(1, Math.sqrt(dx * dx + dy * dy))
    const target = e.relation === 'RELATED' ? 180 : 120
    const f = (d - target) * 0.015
    const fx = (dx / d) * f,
      fy = (dy / d) * f
    a.vx += fx
    a.vy += fy
    b.vx -= fx
    b.vy -= fy
  }
  // 向心 + 阻尼
  for (const n of nodes) {
    n.vx += (W / 2 - n.x) * 0.004
    n.vy += (H / 2 - n.y) * 0.004
    if (n.fixed) {
      n.vx = 0
      n.vy = 0
      continue
    }
    n.vx *= 0.82
    n.vy *= 0.82
    n.x += Math.max(-12, Math.min(12, n.vx))
    n.y += Math.max(-12, Math.min(12, n.vy))
  }

  tickCount++
  if (tickCount < 400) {
    rafId = requestAnimationFrame(tick)
  } else {
    rafId = null
  }
}

// ---------- 可见性 / 高亮 ----------

function searchMatched(n) {
  return searchText.value.trim() && n.name.includes(searchText.value.trim())
}

function isDimmed(id, otherId) {
  // 类型筛选
  const node = simNodes.value.find((n) => n.id === id)
  if (node && activeType.value !== 'ALL' && node.type !== activeType.value) return true
  // 悬停/选中时淡化非邻居
  const focus = hoverId.value || selectedId.value
  if (!focus) return false
  if (id === focus) return false
  if (otherId) return otherId !== focus && !isNeighbor(focus, otherId)
  return !isNeighbor(focus, id)
}

function isNeighbor(aId, bId) {
  return simEdges.value.some(
    (e) => (e.source === aId && e.target === bId) || (e.target === aId && e.source === bId)
  )
}

function isHotEdge(e) {
  const focus = hoverId.value || selectedId.value
  return !!focus && (e.source === focus || e.target === focus)
}

function nodePos(id, axis) {
  const n = simNodes.value.find((n) => n.id === id)
  return n ? n[axis] : 0
}

function nodeColor(n) {
  return TYPE_COLORS[n.type] || TYPE_COLORS.SKILL
}

function typeLabel(t) {
  return (
    { GRAMMAR: 'GRAMMAR', VOCABULARY: 'VOCABULARY', SKILL: 'SKILL', STRATEGY: 'STRATEGY' }[t] ||
    'KNOWLEDGE'
  )
}

// ---------- 邻接 ----------

function neighbors(id) {
  const pres = [],
    sucs = []
  for (const e of simEdges.value) {
    if (e.target === id) pres.push(e.source)
    else if (e.source === id) sucs.push(e.target)
  }
  return { pres, sucs }
}

function nodeName(id) {
  return simNodes.value.find((n) => n.id === id)?.name || id
}

function jumpTo(id) {
  selectedId.value = id
  pathResult.value = null
  const n = simNodes.value.find((n) => n.id === id)
  if (n) {
    view.value = { tx: 0, ty: 0, scale: 1 }
    n.fixed = true
    setTimeout(() => {
      n.fixed = false
    }, 800)
  }
}

function selectNode(n) {
  selectedId.value = n.id
  pathResult.value = null
  loadNodeWrongQuestions(n.id)
}

// 节点关联的未解决错题（与错题本同源）
const nodeWrongQuestions = ref([])
async function loadNodeWrongQuestions(knowledgeId) {
  nodeWrongQuestions.value = []
  try {
    const data = await wrongQuestionsAPI.byKnowledge(knowledgeId, 5)
    nodeWrongQuestions.value = Array.isArray(data) ? data : []
  } catch (e) {
    console.error('加载节点错题失败:', e)
  }
}

// ---------- 交互：拖拽 / 缩放 ----------

let dragNode = null
let panning = false
let lastMouse = null

function onNodeMouseDown(e, n) {
  dragNode = n
  n.fixed = true
  lastMouse = { x: e.clientX, y: e.clientY }
  startSimulation()
}

function onCanvasMouseDown(e) {
  panning = true
  lastMouse = { x: e.clientX, y: e.clientY }
}

function onGlobalMouseMove(e) {
  if (!lastMouse) return
  const dx = e.clientX - lastMouse.x
  const dy = e.clientY - lastMouse.y
  lastMouse = { x: e.clientX, y: e.clientY }

  if (dragNode) {
    const rect = svgRef.value.getBoundingClientRect()
    const sx = rect.width / W,
      sy = rect.height / H
    dragNode.x += dx / sx / view.value.scale
    dragNode.y += dy / sy / view.value.scale
  } else if (panning) {
    view.value.tx += dx
    view.value.ty += dy
  }
}

function onGlobalMouseUp() {
  if (dragNode) dragNode.fixed = false
  dragNode = null
  panning = false
  lastMouse = null
  startSimulation()
}

function onWheel(e) {
  const factor = e.deltaY < 0 ? 1.12 : 0.9
  view.value.scale = Math.max(0.3, Math.min(3, view.value.scale * factor))
  view.value.tx = Math.max(-1500, Math.min(1500, view.value.tx))
  view.value.ty = Math.max(-1200, Math.min(1200, view.value.ty))
}

// ---------- AI ----------

async function runAiSync() {
  syncing.value = true
  try {
    const report = await kgAPI.aiSync()
    ElMessage.success('AI 同步完成')
    console.log('AI 同步报告:', report)
    await loadGraph()
  } catch (e) {
    console.error('AI 同步失败:', e)
  } finally {
    syncing.value = false
  }
}

async function recommendPath(weakness) {
  recommending.value = true
  pathResult.value = null
  try {
    const data = await kgAPI.recommend({
      studentId: Number(userStore.getUserId),
      weaknesses: [weakness]
    })
    pathResult.value = data
    if (!data?.steps?.length) ElMessage.info('未能匹配到相关知识点路径')
  } catch (e) {
    console.error('路径推荐失败:', e)
  } finally {
    recommending.value = false
  }
}
</script>

<style scoped lang="scss">
.kg-page {
  padding: 48px 24px;
  background: var(--bg-page);
  min-height: calc(100vh - 56px);
}
.page-wrap {
  max-width: 1200px;
  margin: 0 auto;
  width: 100%;
}
.page-head {
  margin-bottom: 40px;
  text-align: center;
  .meeko-eyebrow {
    display: block;
    margin-bottom: 12px;
  }
  h1 {
    font-size: var(--fs-h2);
    color: var(--text-1);
    margin-bottom: 12px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-h2);
    line-height: 1.1;
  }
  p {
    font-size: var(--fs-body);
    color: var(--text-3);
  }
}

// 工具栏
.toolbar {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 20px;
  flex-wrap: wrap;
}
.type-filters {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.meeko-input {
  width: 200px;
}
.sync-btn {
  margin-left: auto;
  white-space: nowrap;
}

// 统计
.stats-row {
  display: flex;
  gap: 40px;
  padding: 16px 24px;
  border: 1px solid var(--border-light);
  margin-bottom: 20px;
}
.stat {
  display: flex;
  flex-direction: column;
  gap: 4px;
  .stat-label {
    font-size: var(--fs-small);
    color: var(--text-3);
    letter-spacing: 0.04em;
  }
  .stat-value {
    font-size: 20px;
    font-weight: var(--fw-heavy);
    color: var(--text-1);
    font-variant-numeric: tabular-nums;
  }
}

// 主区域
.main-area {
  display: flex;
  gap: 20px;
  align-items: stretch;
}
.graph-panel {
  flex: 1;
  border: 1px solid var(--border-light);
  min-height: 560px;
  display: flex;
  flex-direction: column;
  min-width: 0;
  &.empty {
    align-items: center;
    justify-content: center;
    gap: 12px;
    padding: 40px;
    .empty-title {
      font-size: 16px;
      font-weight: var(--fw-bold);
      color: var(--text-1);
      margin: 0;
    }
    .empty-hint {
      font-size: 14px;
      color: var(--text-3);
      margin: 0 0 8px;
    }
  }
}
.kg-svg {
  width: 100%;
  flex: 1;
  cursor: grab;
  user-select: none;
  &:active {
    cursor: grabbing;
  }
}

// 边
.kg-edge {
  stroke: #c8c8c8;
  stroke-width: 1;
  transition:
    stroke 0.15s,
    opacity 0.15s;
  &.dim {
    opacity: 0.12;
  }
  &.hot {
    stroke: var(--text-1);
    stroke-width: 1.5;
  }
}

// 节点
.kg-node {
  cursor: pointer;
  circle {
    transition: r 0.15s;
  }
  &.dim circle {
    opacity: 0.15;
  }
  &.dim text {
    opacity: 0.2;
  }
  &.matched circle {
    stroke-width: 3;
  }
  &:hover .kg-node-body,
  &.selected .kg-node-body,
  &.matched .kg-node-body {
    stroke: #fff;
    filter: drop-shadow(0 0 3px rgba(15, 23, 42, 0.25));
  }
}
.kg-label {
  font-size: 11px;
  fill: #5a5a5a;
  pointer-events: none;
  .kg-node:hover &,
  .kg-node.selected & {
    fill: var(--text-1);
    font-weight: 600;
  }
}

// 图例
.legend {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 10px 16px;
  border-top: 1px solid var(--border-light);
  flex-wrap: wrap;
}
.legend-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: var(--fs-small);
  color: var(--text-3);
}
.legend-sep {
  width: 1px;
  height: 14px;
  background: var(--border-light);
}
.dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  display: inline-block;
  border: 1.5px solid var(--text-1);
}
.dot-grammar {
  background: #d90429;
  border-color: #d90429;
}
.dot-vocab {
  background: #0e9384;
  border-color: #0e9384;
}
.dot-skill {
  background: #2557e0;
  border-color: #2557e0;
}
.dot-strategy {
  background: #f07a00;
  border-color: #f07a00;
}
.dot-weak {
  background: #64748b;
  border-color: #f07a00;
  border-style: dashed;
}

// 详情面板
.detail-panel {
  width: 300px;
  border: 1px solid var(--border-light);
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  overflow-y: auto;
  max-height: 640px;
}
.detail-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.close-link {
  font-size: 13px;
}
.detail-title {
  font-size: 20px;
  font-weight: var(--fw-heavy);
  color: var(--text-1);
  margin: 0;
  letter-spacing: var(--tracking-tight);
}
.detail-stats {
  display: flex;
  gap: 32px;
  padding: 12px 0;
  border-top: 1px solid var(--border-light);
  border-bottom: 1px solid var(--border-light);
}
.detail-desc {
  font-size: 14px;
  color: var(--text-3);
  line-height: 1.7;
  margin: 0;
}
.detail-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  .meeko-eyebrow {
    display: block;
  }
}
/* 关联错题列表 */
.wrong-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  .wrong-item {
    border: 1px solid rgba(229, 72, 77, 0.25);
    background: rgba(229, 72, 77, 0.04);
    padding: 8px 10px;
    border-radius: 4px;
    .wrong-stem {
      font-size: 12px;
      color: var(--text-1);
      line-height: 1.6;
      margin-bottom: 4px;
      display: -webkit-box;
      -webkit-line-clamp: 2;
      -webkit-box-orient: vertical;
      overflow: hidden;
    }
    .wrong-meta {
      display: flex;
      justify-content: space-between;
      align-items: center;
      font-size: 11px;
      color: #c53537;
      .meeko-link {
        font-size: 11px;
      }
    }
  }
}
.chip-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.chip {
  font-size: 13px;
  border: 1px solid var(--border-light);
  padding: 4px 10px;
}
.path-btn {
  width: 100%;
}
.path-result {
  border-top: 1px solid var(--border-light);
  padding-top: 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.path-summary {
  font-size: 13px;
  color: var(--text-3);
  margin: 0;
}
.path-steps {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
  li {
    display: flex;
    align-items: center;
    gap: 10px;
    font-size: 13px;
  }
  .step-num {
    font-variant-numeric: tabular-nums;
    color: var(--text-3);
    min-width: 16px;
  }
  .step-name {
    color: var(--text-1);
    font-weight: 500;
  }
  .step-reason {
    color: var(--text-3);
    margin-left: auto;
    font-size: 12px;
  }
}
</style>
