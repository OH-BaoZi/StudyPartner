<template>
  <div class="report-page tasks-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">LEARNING REPORT</span>
        <h1>学习报告</h1>
        <p>从练习记录看清学习情况，找到下一步的重点</p>
      </div>

      <div v-if="loading" class="loading-state" role="status">正在汇总本期学习记录…</div>
      <div v-else-if="loadError" class="empty-state" role="alert">
        <p>{{ loadError }}</p>
        <button type="button" class="meeko-btn" @click="loadReport">重新加载</button>
      </div>

      <!-- 能力成长对比：历次诊断快照的六维变化（学习前后效果对比） -->
      <section v-if="!loading && report" class="growth-section animate-fade-up">
        <div class="growth-head">
          <span class="meeko-eyebrow">GROWTH</span>
          <h2>能力成长对比</h2>
          <p>本期六维画像快照：诊断、任务训练与 AI 反思重估；画像变化不代表考试成绩提高。</p>
        </div>

        <div v-if="!history.length" class="growth-empty">
          本期暂无学情快照。完成一次<a class="growth-link" @click="$router.push('/diagnosis')"
            >学情诊断</a
          >后，可查看能力变化趋势和同一时间点的六项能力对比。
        </div>

        <template v-else>
          <div class="chart-toolbar">
            <div class="chart-type-switch" role="group" aria-label="图表类型">
              <button
                type="button"
                :class="{ active: chartType === 'line' }"
                :aria-pressed="chartType === 'line'"
                aria-controls="ability-chart-panel"
                @click="chartType = 'line'"
              >折线图</button>
              <button
                type="button"
                :class="{ active: chartType === 'bar' }"
                :aria-pressed="chartType === 'bar'"
                aria-controls="ability-chart-panel"
                @click="chartType = 'bar'"
              >柱状图</button>
            </div>
            <p class="chart-purpose">{{ isLineChart ? '查看能力随时间的变化' : '对比同一时间点的六项能力' }}</p>
          </div>

          <div id="ability-chart-panel">
            <template v-if="isLineChart">
              <!-- 首次诊断 vs 最新：六维差值徽章 -->
              <div class="delta-grid">
                <button
                  v-for="d in deltaList"
                  :key="d.key"
                  type="button"
                  class="delta-card"
                  :class="{ active: selectedDimension === d.key }"
                  :style="{ '--dimension-color': d.color }"
                  :aria-pressed="selectedDimension === d.key"
                  aria-controls="growth-trend-chart"
                  @click="toggleDimension(d.key)"
                >
                  <span class="delta-label" :style="{ color: d.color }">{{ d.label }}</span>
                  <span class="delta-values">
                    <span class="v-first">{{ d.first ?? '—' }}</span>
                    <span class="arrow">→</span>
                    <span class="v-latest">{{ d.latest ?? '—' }}</span>
                  </span>
                  <span class="delta-badge" :class="d.trend">
                    <template v-if="d.trend === 'up'">↑ {{ d.diff }}</template>
                    <template v-else-if="d.trend === 'down'">↓ {{ -d.diff }}</template>
                    <template v-else-if="d.trend === 'flat'">持平</template>
                    <template v-else-if="d.trend === 'single'">待对比</template>
                    <template v-else>暂无依据</template>
                  </span>
                </button>
              </div>

              <!-- SVG 能力折线：支持单维度与全部维度切换 -->
              <div class="growth-chart">
                <div class="growth-chart-head">
                  <h3 :style="{ color: activeDimension?.color }">{{ activeDimension ? activeDimension.label + '变化趋势' : '六维能力变化趋势' }}</h3>
                  <span>{{ activeDimension ? '再次点击已选模块查看全部' : '点击上方模块单独查看' }}</span>
                </div>
                <div id="growth-trend-chart" class="growth-chart-plot">
                  <svg
                    :viewBox="'0 0 ' + chartW + ' ' + chartH"
                    preserveAspectRatio="xMidYMid meet"
                    role="img"
                    :aria-label="chartLabel"
                  >
                    <title>{{ chartLabel }}</title>
                    <!-- 横向网格线 -->
                    <line
                      v-for="g in gridScores"
                      :key="'g' + g"
                      :x1="pad.l"
                      :x2="chartW - pad.r"
                      :y1="yAt(g)"
                      :y2="yAt(g)"
                      stroke="#eceef2"
                      stroke-width="1"
                    />
                    <text
                      v-for="g in gridScores"
                      :key="'gt' + g"
                      :x="pad.l - 6"
                      :y="yAt(g) + 3"
                      text-anchor="end"
                      font-size="9"
                      fill="#9aa1ac"
                    >
                      {{ g }}
                    </text>

                    <!-- AI 反思重估时点：橙色竖带 -->
                    <rect
                      v-for="(b, bi) in reflectionBands"
                      :key="'b' + bi"
                      :x="b.x - b.w / 2"
                      :y="pad.t"
                      :width="b.w"
                      :height="chartH - pad.t - pad.b"
                      fill="rgba(240, 122, 0, 0.07)"
                    />

                    <!-- 根据选择显示单条或全部折线与数据点 -->
                    <g v-for="s in visibleSeries" :key="s.key" :data-dimension="s.key">
                      <polyline
                        v-if="s.points.length > 1"
                        :points="s.polyline"
                        fill="none"
                        :stroke="s.color"
                        stroke-width="2"
                        stroke-linejoin="round"
                        stroke-linecap="round"
                      />
                      <circle
                        v-for="(p, pi) in s.points"
                        :key="s.key + '-' + pi"
                        :cx="p.x"
                        :cy="p.y"
                        r="3"
                        :fill="s.color"
                        stroke="#fff"
                        stroke-width="1"
                      >
                        <title>
                          {{ s.label }} {{ p.score }} 分 · {{ fmtDate(p.snap.diagnosedAt) }} ·
                          {{ sourceLabel(p.snap.source) }}
                        </title>
                      </circle>
                    </g>

                    <!-- X 轴时间标签 -->
                    <text
                      v-for="t in xLabels"
                      :key="'x' + t.i"
                      :x="t.x"
                      :y="chartH - 8"
                      text-anchor="middle"
                      font-size="9"
                      :fill="t.source === 'REFLECTION' ? '#f07a00' : t.source === 'TASK' ? '#0e9384' : '#9aa1ac'"
                    >
                      {{ t.date }}
                    </text>
                  </svg>
                </div>
                <div class="growth-legend">
                  <span v-for="d in visibleSeries" :key="d.key" class="legend-item">
                    <i :style="{ background: d.color }"></i>{{ d.label }}
                  </span>
                </div>
                <p v-if="!hasVisibleScores" class="growth-note">
                  本期{{ activeDimension?.label || '六维能力' }}暂无评分数据，暂无法绘制数据点。
                </p>
                <p v-if="history.length === 1" class="growth-note single-snapshot-note">
                  本期只有 1 次学情记录（{{ sourceLabel(history[0].source) }}），图中展示已记录的能力数据点；累积至少两次记录后显示变化折线。
                </p>
                <p v-if="hasReflection" class="growth-note">
                  橙色竖带为 AI 反思重估时点（基于练习与掌握度数据的学情重估，非实测考试分数）
                </p>
              </div>
            </template>

            <div v-else class="bar-chart-view">
              <div class="snapshot-picker">
                <label for="comparison-snapshot">学情时间</label>
                <select id="comparison-snapshot" v-model="selectedSnapshotIndex">
                  <option v-for="(snapshot, index) in history" :key="snapshot.id ?? index" :value="index">
                    {{ index === 0 ? '最新 · ' : '' }}{{ formatSnapshotTime(snapshot.diagnosedAt) }} · {{ sourceLabel(snapshot.source) }}
                  </option>
                </select>
              </div>
              <AbilityComparisonChart
                :dimensions="comparisonDimensions"
                :recorded-at="formatSnapshotTime(selectedSnapshot?.diagnosedAt)"
                :source-label="sourceLabel(selectedSnapshot?.source)"
              />
              <p v-if="selectedSnapshot?.source === 'REFLECTION'" class="growth-note">
                本次为 AI 反思重估（基于练习与掌握度数据的学情重估，非实测考试分数）
              </p>
            </div>
          </div>
        </template>
      </section>

      <template v-if="!loading && stats">
        <!-- 概览卡片 -->
        <section class="overview-cards animate-fade-up">
          <div class="stat-card">
            <span class="card-value">{{ stats.recordCount }}</span>
            <span class="card-label">练习记录</span>
          </div>
          <div class="stat-card">
            <span class="card-value">{{ stats.scoredCount }}</span>
            <span class="card-label">已有评分</span>
          </div>
          <div class="stat-card">
            <span class="card-value">{{ stats.averageScore ?? '—' }}</span>
            <span class="card-label">练习均分</span>
          </div>
          <div class="stat-card">
            <span class="card-value">{{ stats.studyDays }}<span class="unit">天</span></span>
            <span class="card-label">本期学习天数</span>
          </div>
          <div class="stat-card">
            <span class="card-value">{{ formatDuration(stats.durationMinutes) }}</span>
            <span class="card-label">记录学习时长</span>
          </div>
          <div class="stat-card">
            <span class="card-value">{{ stats.accuracyRate == null ? '—' : stats.accuracyRate + '%' }}</span>
            <span class="card-label">已记录题目正确率</span>
          </div>
        </section>

        <!-- 按类型统计 -->
        <section
          class="type-section animate-fade-up"
          v-if="stats.types.length"
        >
          <span class="meeko-eyebrow">BY TYPE</span>
          <div class="type-grid">
            <div
              v-for="t in stats.types"
              :key="t.taskType"
              class="type-card"
              :style="{ borderLeftColor: typeColor(t.taskType) }"
            >
              <div class="type-head">
                <span class="type-name">{{ t.label }}</span>
                <span class="type-count">{{ t.count }}次</span>
              </div>
              <div class="type-bar-wrap">
                <div
                  class="type-bar"
                  :style="{ width: (t.averageScore ?? 0) + '%', background: typeColor(t.taskType) }"
                ></div>
              </div>
              <div class="type-foot">
                <span>{{ t.averageScore == null ? '暂无评分' : '练习均分 ' + t.averageScore }}</span>
              </div>
            </div>
          </div>
        </section>

        <!-- 全部历史的每月练习记录 -->
        <section
          class="daily-section animate-fade-up"
          v-if="report && report.activity.length"
        >
          <span class="meeko-eyebrow">LEARNING ACTIVITY</span>
          <h2 class="activity-title">每月练习记录</h2>
          <div class="daily-grid monthly-grid">
            <div
              v-for="d in report.activity"
              :key="d.date"
              class="daily-cell"
              :class="{ 'has-data': d.count > 0 }"
              :title="d.date + ': ' + d.count + '次练习'"
            >
              <span class="daily-date">{{ d.date }}</span>
              <span class="daily-count">{{ d.count }}</span>
            </div>
          </div>
        </section>

      </template>

      <LearningReportNarrative v-if="!loading && report" :report="report" :analyzing="analyzing" :analysis-error="analysisError" @analyze="analyzeReport" />

      <div class="back-link animate-fade-up">
        <a class="meeko-link" @click="$router.push('/learning/tasks')">← 返回学习中心</a>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { useStudentStore } from '@/stores/modules/student'
import { learningAPI } from '@/api/modules/learning'
import { lineX, scaleY, pickLabelIndexes } from '@/utils/chartGeometry'
import AbilityComparisonChart from '@/components/learning/AbilityComparisonChart.vue'
import LearningReportNarrative from '@/components/learning/LearningReportNarrative.vue'

const studentStore = useStudentStore()
const report = ref(/** @type {import('@/types/report').LearningReport | null} */ (null))
const stats = computed(() => report.value?.statistics)
const loading = ref(true)
const loadError = ref('')
const analyzing = ref(false)
const analysisError = ref('')
let requestVersion = 0
let requestController

// ===== 能力成长对比（诊断快照） =====
// 报告接口返回范围内的完整快照，转为倒序以沿用快照选择器的“最新”选项。
const history = computed(() => [...(report.value?.diagnosisHistory || [])].reverse())
const chartType = ref('line')
const isLineChart = computed(() => chartType.value === 'line')
const selectedSnapshotIndex = ref(0)

const dimensions = [
  { key: 'vocabularyScore', label: '词汇', color: '#0e9384' },
  { key: 'grammarScore', label: '语法', color: '#d90429' },
  { key: 'readingScore', label: '阅读', color: '#2557e0' },
  { key: 'listeningScore', label: '听力', color: '#f07a00' },
  { key: 'writingScore', label: '写作', color: '#8338ec' },
  { key: 'speakingScore', label: '口语', color: '#db2777' }
]
const selectedDimension = ref(/** @type {string | null} */ (null))
const activeDimension = computed(() => dimensions.find(d => d.key === selectedDimension.value))
const chartLabel = computed(() => activeDimension.value ? activeDimension.value.label + '能力变化趋势' : '六维能力变化趋势')
const toggleDimension = (key) => {
  selectedDimension.value = selectedDimension.value === key ? null : key
}

const SOURCE_LABELS = {
  EXAM: '试卷诊断',
  CHAT: '对话诊断',
  FILE: '资料诊断',
  TASK: '任务训练',
  REFLECTION: 'AI 反思重估'
}
const sourceLabel = (s) => SOURCE_LABELS[s] || '学情诊断'

const chartW = 640
const chartH = 240
const pad = { l: 34, r: 16, t: 14, b: 30 }
const gridScores = [0, 25, 50, 75, 100]

const num = (v) => {
  if (v == null) return null
  const n = Number(v)
  return Number.isFinite(n) ? Math.round(n) : null
}

// 后端按 diagnosed_at desc 返回，图表 x 轴需要时间升序
const sortedHistory = computed(() => [...history.value].slice().reverse())
const hasReflection = computed(() => sortedHistory.value.some((h) => h.source === 'REFLECTION'))
// 柱状图的六维数据始终来自同一条快照，默认使用后端倒序返回的最新记录。
const selectedSnapshot = computed(() => history.value[selectedSnapshotIndex.value])
const comparisonDimensions = computed(() => dimensions.map(d => ({
  ...d,
  score: selectedSnapshot.value?.[d.key]
})))
const formatSnapshotTime = (iso) => iso ? String(iso).replace('T', ' ').slice(0, 16) : '时间未记录'

// 首次诊断 vs 最新：六维差值
const deltaList = computed(() => {
  const snaps = sortedHistory.value
  if (!snaps.length) return []
  const first = snaps[0]
  const latest = snaps[snaps.length - 1]
  return dimensions.map((d) => {
    const a = num(first[d.key])
    const b = num(latest[d.key])
    const diff = a == null || b == null ? null : b - a
    return {
      key: d.key,
      label: d.label,
      color: d.color,
      first: a,
      latest: b,
      diff,
      trend: diff == null ? 'unknown' : snaps.length === 1 ? 'single' : diff > 0 ? 'up' : diff < 0 ? 'down' : 'flat'
    }
  })
})

// ===== SVG 几何计算（纯函数已抽到 utils/chartGeometry.js，便于单测） =====
const xAt = (i, n) => lineX(i, n, chartW, pad)
const yAt = (score) => scaleY(score, chartH, pad)

const shortDate = (iso) =>
  iso == null || iso === '' ? '' : String(iso).slice(5, 10).replace('-', '/')
const fmtDate = (iso) => (iso == null || iso === '' ? '' : String(iso).slice(0, 10))

// X 轴标签：点多时隔抽稀，末点必显示
const xLabels = computed(() => {
  const snaps = sortedHistory.value
  const n = snaps.length
  if (!n) return []
  const shown = new Set(pickLabelIndexes(n, 6))
  return snaps
    .map((h, i) => ({
      i,
      x: xAt(i, n),
      date: shortDate(h.diagnosedAt),
      source: h.source,
      show: shown.has(i)
    }))
    .filter((t) => t.show)
})

const reflectionBands = computed(() => {
  const snaps = sortedHistory.value
  const n = snaps.length
  const w = n > 1 ? Math.max(3, ((chartW - pad.l - pad.r) / (n - 1)) * 0.5) : 8
  return snaps
    .map((h, i) => ({ x: xAt(i, n), source: h.source }))
    .filter((p) => p.source === 'REFLECTION')
    .map((p) => ({ x: p.x, w }))
})

// 每个维度的折线点集
const series = computed(() => {
  const snaps = sortedHistory.value
  const n = snaps.length
  return dimensions.map((d) => {
    const points = snaps.map((h, i) => ({
      x: xAt(i, n),
      y: yAt(h[d.key]),
      score: num(h[d.key]),
      snap: h
    })).filter(point => point.score != null)
    return {
      ...d,
      points,
      polyline: points.map((p) => p.x + ',' + p.y).join(' ')
    }
  })
})
const visibleSeries = computed(() => selectedDimension.value ? series.value.filter(s => s.key === selectedDimension.value) : series.value)
const hasVisibleScores = computed(() => visibleSeries.value.some(s => s.points.length))

function formatDuration(minutes) {
  if (!minutes || minutes === 0) return '0min'
  if (minutes < 60) return minutes + 'min'
  const h = Math.floor(minutes / 60)
  const m = minutes % 60
  return m > 0 ? h + 'h ' + m + 'min' : h + 'h'
}

function typeColor(type) {
  const map = {
    VOCABULARY: '#0e9384',
    LISTENING: '#0e9384',
    SPEAKING: '#d90429',
    READING: '#2557e0',
    GRAMMAR: '#d90429',
    WRITING: '#f07a00',
    TRANSLATION: '#7c3aed'
  }
  return map[type] || '#888'
}

const loadReport = async () => {
  const version = ++requestVersion
  requestController?.abort()
  requestController = new AbortController()
  report.value = null
  selectedSnapshotIndex.value = 0
  loadError.value = ''
  analysisError.value = ''
  analyzing.value = false
  loading.value = true
  try {
    if (!studentStore.getUserId) throw new Error('请登录后查看学习报告')
    const data = await learningAPI.getReport('ALL', requestController.signal)
    if (version === requestVersion) report.value = data
  } catch (error) {
    if (version === requestVersion) loadError.value = error.response?.data?.message ||
      (error.response?.status >= 500 ? '学习报告服务暂时不可用，请稍后重试' : error.message) || '学习报告加载失败，请稍后重试'
  } finally {
    if (version === requestVersion) loading.value = false
  }
}

const analyzeReport = async () => {
  if (analyzing.value || !report.value?.statistics.recordCount) return
  const version = requestVersion
  analyzing.value = true
  analysisError.value = ''
  try {
    const data = await learningAPI.analyzeReport('ALL', requestController.signal)
    if (version === requestVersion) report.value = data
  } catch (error) {
    if (version === requestVersion) analysisError.value = error.response?.data?.message ||
      (error.response?.status >= 500 ? 'AI 分析服务暂时不可用' : error.message) || 'AI 分析失败'
  } finally {
    if (version === requestVersion) analyzing.value = false
  }
}

onMounted(loadReport)
onBeforeUnmount(() => {
  requestVersion++
  requestController?.abort()
})
</script>

<style scoped lang="scss">
.report-page {
  padding-bottom: 80px;
}

.activity-title { font-size: 18px; margin: 8px 0 12px; }

/* ===== 能力成长对比 ===== */
.growth-section {
  margin-bottom: 36px;
  border: 1px solid var(--border-light);
  background: var(--bg-page);
  padding: 24px;
}

.growth-head {
  h2 {
    font-size: 20px;
    font-weight: 700;
    color: var(--text-1);
    margin: 4px 0 2px;
    letter-spacing: -0.3px;
  }
  p {
    font-size: 12px;
    color: var(--text-3);
    margin: 0 0 18px;
  }
}

.growth-empty {
  font-size: 13px;
  color: var(--text-3);
  padding: 18px 0 6px;

  .growth-link {
    color: #2b6de5;
    cursor: pointer;
    text-decoration: underline;
    text-underline-offset: 2px;
    margin: 0 2px;
  }
}

.chart-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px 16px;
  margin-bottom: 18px;
}

.chart-type-switch {
  display: inline-flex;
  gap: 4px;
  padding: 4px;
  border: 1px solid var(--border-light);
  border-radius: 8px;
  background: var(--bg-soft);

  button {
    padding: 8px 18px;
    border: 1px solid transparent;
    border-radius: 5px;
    background: transparent;
    color: var(--text-3);
    font: inherit;
    font-size: 13px;
    cursor: pointer;
    transition: var(--transition-fast);

    &:hover {
      color: var(--text-1);
    }

    &.active {
      border-color: #bfdbfe;
      background: #eff6ff;
      color: #1d4ed8;
      font-weight: 600;
    }

    &:focus-visible {
      outline: 2px solid #2557e0;
      outline-offset: 2px;
    }
  }
}

.chart-purpose {
  margin: 0;
  color: var(--text-3);
  font-size: 12px;
}

.snapshot-picker {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 12px;
  margin-bottom: 20px;
  color: var(--text-2);
  font-size: 12px;

  label {
    flex-shrink: 0;
  }

  select {
    min-width: 0;
    max-width: 100%;
    padding: 9px 10px;
    border: 1px solid var(--border-light);
    border-radius: 5px;
    background: var(--bg-card);
    color: var(--text-2);
    font: inherit;
    cursor: pointer;

    &:focus-visible {
      outline: 2px solid #2557e0;
      outline-offset: 2px;
    }
  }
}

.delta-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 18px;
}

.delta-card {
  display: flex;
  align-items: center;
  gap: 8px;
  border: 1px solid var(--border-light);
  padding: 10px 12px;
  background: var(--bg-soft);
  min-width: 0;
  color: var(--text-1);
  font-family: inherit;
  text-align: left;
  cursor: pointer;
  transition: var(--transition-fast);

  &:hover {
    border-color: var(--dimension-color);
  }

  &:focus-visible {
    outline: 2px solid var(--dimension-color);
    outline-offset: 2px;
  }

  &.active {
    border-color: var(--dimension-color);
    background: color-mix(in srgb, var(--dimension-color) 6%, white);
    box-shadow: inset 0 0 0 1px var(--dimension-color);
  }

  .delta-label {
    font-size: 12px;
    font-weight: 600;
    min-width: 28px;
  }

  .delta-values {
    flex: 1;
    display: flex;
    align-items: baseline;
    gap: 5px;
    font-variant-numeric: tabular-nums;

    .v-first {
      font-size: 13px;
      color: var(--text-3);
    }
    .arrow {
      font-size: 11px;
      color: var(--text-4, #bbb);
    }
    .v-latest {
      font-size: 18px;
      font-weight: 700;
      color: var(--text-1);
    }
  }

  .delta-badge {
    font-size: 12px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    padding: 1px 7px;
    border-radius: 10px;

    &.up {
      color: #177a4c;
      background: rgba(34, 160, 107, 0.12);
    }
    &.down {
      color: #c53537;
      background: rgba(229, 72, 77, 0.1);
    }
    &.flat {
      color: var(--text-3);
      background: var(--bg-page);
    }
  }
}

.growth-chart {
  margin-top: 4px;

  svg {
    width: 100%;
    height: auto;
    display: block;
  }
}

.growth-chart-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;

  h3 {
    margin: 0;
    font-size: 14px;
    font-weight: 600;
  }

  span {
    color: var(--text-3);
    font-size: 12px;
  }
}

.growth-chart-plot {
  overflow-x: auto;
}

.growth-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 10px;

  .legend-item {
    display: inline-flex;
    align-items: center;
    gap: 5px;
    font-size: 11px;
    color: var(--text-2);

    i {
      width: 9px;
      height: 9px;
      border-radius: 2px;
      display: inline-block;
    }
  }
}

.growth-note {
  margin-top: 8px;
  font-size: 11px;
  color: var(--text-3);
}

@media (max-width: 600px) {
  .page-wrap {
    padding: 40px 12px;
  }

  .growth-section {
    padding: 16px 12px;
  }

  .delta-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 8px;
  }

  .delta-card {
    display: grid;
    grid-template-columns: minmax(0, 1fr) auto;
    gap: 6px;
    padding: 10px 8px;

    .delta-label {
      min-width: 0;
    }

    .delta-values {
      grid-column: 1 / -1;
      grid-row: 2;
    }

    .delta-badge {
      grid-column: 2;
      grid-row: 1;
      padding: 1px 5px;
    }
  }

  .growth-chart svg {
    min-width: 520px;
  }
}

/* 概览卡片 */
.overview-cards {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 1px;
  background: var(--border-light);
  border: 1px solid var(--border-light);
  margin-bottom: 32px;
}

.stat-card {
  background: var(--bg-page);
  padding: 28px 20px;
  text-align: center;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.card-value {
  font-size: 32px;
  font-weight: 700;
  color: var(--text-1);
  letter-spacing: -0.5px;
  .unit {
    font-size: 16px;
    font-weight: 400;
    margin-left: 2px;
  }
}

.card-label {
  font-size: 12px;
  color: var(--text-3);
  text-transform: uppercase;
  letter-spacing: 1px;
}

/* 完成率进度条 */
.progress-section {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 32px;
}

.progress-bar-wrap {
  flex: 1;
  height: 6px;
  background: #eee;
  border-radius: 3px;
  overflow: hidden;
}

.progress-bar {
  height: 100%;
  background: var(--text-1);
  border-radius: 3px;
  transition: width 0.6s ease;
}

.progress-label {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-1);
  min-width: 36px;
  text-align: right;
}

/* 按类型统计 */
.type-section {
  margin-bottom: 32px;
}

.type-grid {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 12px;
}

.type-card {
  border: 1px solid var(--border-light);
  border-left: 3px solid;
  padding: 14px 16px;
}

.type-head {
  display: flex;
  justify-content: space-between;
  margin-bottom: 8px;
}

.type-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-1);
}

.type-count {
  font-size: 12px;
  color: var(--text-3);
}

.type-bar-wrap {
  height: 5px;
  background: #eee;
  border-radius: 3px;
  overflow: hidden;
  margin-bottom: 6px;
}

.type-bar {
  height: 100%;
  border-radius: 3px;
  transition: width 0.6s ease;
}

.type-foot {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: var(--text-3);
}

/* 最近7天 */
.daily-section {
  margin-bottom: 32px;
}

.daily-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(65px, 1fr));
  gap: 1px;
  background: var(--border-light);
  border: 1px solid var(--border-light);
  margin-top: 12px;
}

.daily-cell {
  background: var(--bg-page);
  padding: 16px 8px;
  text-align: center;
  display: flex;
  flex-direction: column;
  gap: 4px;
  transition: background 0.2s;

  &.has-data {
    background: #f5f5f5;
  }

  &.is-today {
    .daily-date {
      font-weight: 700;
      color: var(--text-1);
    }
  }

  .daily-date {
    font-size: 11px;
    color: var(--text-3);
    text-transform: uppercase;
    letter-spacing: 0.5px;
  }

  .daily-count {
    font-size: 18px;
    font-weight: 600;
    color: var(--text-1);
  }
}

.monthly-grid { grid-template-columns: repeat(auto-fit, minmax(90px, 1fr)); }

/* 周趋势柱状图 */
.weekly-section {
  margin-bottom: 32px;
}

.weekly-chart {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  height: 180px;
  padding: 0 12px;
  margin-top: 12px;
  border-bottom: 1px solid var(--border-light);
}

.weekly-bar-group {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  height: 100%;
}

.bar-stack {
  flex: 1;
  width: 100%;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  padding-bottom: 0;
}

.bar-fill {
  width: 70%;
  max-width: 40px;
  background: var(--text-1);
  border-radius: 2px 2px 0 0;
  min-height: 4px;
  transition: height 0.5s ease;
}

.bar-label {
  font-size: 10px;
  color: var(--text-3);
  margin-top: 6px;
  white-space: nowrap;
}

.bar-sub {
  font-size: 10px;
  color: var(--text-3);
  margin-top: 2px;
}

/* 空状态 */
.empty-state {
  text-align: center;
  padding: 60px 0;
  p {
    color: var(--text-3);
    margin-bottom: 20px;
  }
}

.loading-state {
  text-align: center;
  padding: 60px 0;
  color: var(--text-3);
}
</style>
