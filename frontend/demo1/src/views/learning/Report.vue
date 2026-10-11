<template>
  <div class="report-page tasks-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">LEARNING REPORT</span>
        <h1>学习报告</h1>
        <p>追踪你的学习数据，看清进步轨迹</p>
      </div>

      <div v-if="loading" class="loading-state">加载中...</div>

      <!-- 能力成长对比：历次诊断快照的六维变化（学习前后效果对比） -->
      <section v-if="!loading && !historyLoading" class="growth-section animate-fade-up">
        <div class="growth-head">
          <span class="meeko-eyebrow">GROWTH</span>
          <h2>能力成长对比</h2>
          <p>学习前后的六维分数变化：实测诊断 + 任务训练 + AI 反思重估</p>
        </div>

        <div v-if="!history.length" class="growth-empty">
          还没有学情诊断记录。完成一次<a class="growth-link" @click="$router.push('/diagnosis')"
            >学情诊断</a
          >后，这里会画出你的成长曲线。
        </div>

        <template v-else>
          <!-- 首次诊断 vs 最新：六维差值徽章 -->
          <div class="delta-grid">
            <div v-for="d in deltaList" :key="d.key" class="delta-card">
              <span class="delta-label" :style="{ color: d.color }">{{ d.label }}</span>
              <span class="delta-values">
                <span class="v-first">{{ d.first }}</span>
                <span class="arrow">→</span>
                <span class="v-latest">{{ d.latest }}</span>
              </span>
              <span class="delta-badge" :class="d.trend">
                <template v-if="d.trend === 'up'">↑ {{ d.diff }}</template>
                <template v-else-if="d.trend === 'down'">↓ {{ -d.diff }}</template>
                <template v-else>持平</template>
              </span>
            </div>
          </div>

          <!-- SVG 六维折线：快照≥2 才有曲线 -->
          <div v-if="history.length > 1" class="growth-chart">
            <svg
              :viewBox="'0 0 ' + chartW + ' ' + chartH"
              preserveAspectRatio="xMidYMid meet"
              role="img"
            >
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

              <!-- 六维折线与数据点 -->
              <g v-for="s in series" :key="s.key">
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
            <div class="growth-legend">
              <span v-for="d in dimensions" :key="d.key" class="legend-item">
                <i :style="{ background: d.color }"></i>{{ d.label }}
              </span>
            </div>
            <p v-if="hasReflection" class="growth-note">
              橙色竖带为 AI 反思重估时点（基于练习与掌握度数据的学情重估，非实测考试分数）
            </p>
          </div>
          <div v-else class="growth-empty">
            已有 1 次学情记录（{{
              sourceLabel(history?.[0]?.source)
            }}）。继续学习后，这里将展示学习前后的对比曲线。
          </div>
        </template>
      </section>

      <template v-else-if="stats">
        <!-- 概览卡片 -->
        <section class="overview-cards animate-fade-up">
          <div class="stat-card">
            <span class="card-value">{{ stats.totalTasks || 0 }}</span>
            <span class="card-label">总任务数</span>
          </div>
          <div class="stat-card">
            <span class="card-value">{{ stats.completedTasks || 0 }}</span>
            <span class="card-label">已完成</span>
          </div>
          <div class="stat-card">
            <span class="card-value">{{ stats.averageScore || 0 }}</span>
            <span class="card-label">平均分</span>
          </div>
          <div class="stat-card">
            <span class="card-value">{{ stats.streakDays || 0 }}<span class="unit">天</span></span>
            <span class="card-label">连续学习</span>
          </div>
          <div class="stat-card">
            <span class="card-value">{{ formatDuration(stats.totalDurationMinutes) }}</span>
            <span class="card-label">总学习时长</span>
          </div>
          <div class="stat-card">
            <span class="card-value">{{ stats.todayTasks || 0 }}</span>
            <span class="card-label">今日任务</span>
          </div>
        </section>

        <!-- 完成率进度条 -->
        <section class="progress-section animate-fade-up">
          <span class="meeko-eyebrow">COMPLETION RATE</span>
          <div class="progress-bar-wrap">
            <div class="progress-bar" :style="{ width: (stats.completionRate || 0) + '%' }"></div>
          </div>
          <span class="progress-label">{{ stats.completionRate || 0 }}%</span>
        </section>

        <!-- 按类型统计 -->
        <section
          class="type-section animate-fade-up"
          v-if="stats.typeBreakdown && stats.typeBreakdown.length"
        >
          <span class="meeko-eyebrow">BY TYPE</span>
          <div class="type-grid">
            <div
              v-for="t in stats.typeBreakdown"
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
                  :style="{ width: t.avgScore + '%', background: typeColor(t.taskType) }"
                ></div>
              </div>
              <div class="type-foot">
                <span>均分 {{ t.avgScore }}</span>
                <span>{{ formatDuration(t.totalDuration) }}</span>
              </div>
            </div>
          </div>
        </section>

        <!-- 最近7天热力图 -->
        <section
          class="daily-section animate-fade-up"
          v-if="stats.last7Days && stats.last7Days.length"
        >
          <span class="meeko-eyebrow">LAST 7 DAYS</span>
          <div class="daily-grid">
            <div
              v-for="d in paddedLast7Days"
              :key="d.date"
              class="daily-cell"
              :class="{
                'has-data': d.taskCount > 0,
                'is-today': d.date === todayStr
              }"
              :title="d.date + ': ' + d.taskCount + '个任务'"
            >
              <span class="daily-date">{{ formatDayLabel(d.date) }}</span>
              <span class="daily-count">{{ d.taskCount > 0 ? d.taskCount : '—' }}</span>
            </div>
          </div>
        </section>

        <!-- 周趋势 -->
        <section
          class="weekly-section animate-fade-up"
          v-if="stats.weeklyTrend && stats.weeklyTrend.length"
        >
          <span class="meeko-eyebrow">WEEKLY TREND</span>
          <div class="weekly-chart">
            <div v-for="w in stats.weeklyTrend" :key="w.week" class="weekly-bar-group">
              <div class="bar-stack">
                <div class="bar-fill" :style="{ height: Math.max(4, w.avgScore) + '%' }"></div>
              </div>
              <span class="bar-label">{{ w.week }}</span>
              <span class="bar-sub">{{ w.taskCount }}项</span>
            </div>
          </div>
        </section>
      </template>

      <div v-else class="empty-state animate-fade-up">
        <p>暂无学习数据，快去完成一些学习任务吧！</p>
        <router-link to="/learning/tasks" class="meeko-btn">去学习 →</router-link>
      </div>

      <div class="back-link animate-fade-up">
        <a class="meeko-link" @click="$router.push('/learning/tasks')">← 返回学习中心</a>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useStudentStore } from '@/stores/modules/student'
import { learningAPI } from '@/api/modules/learning'
import { diagnosisAPI } from '@/api/modules/diagnosis'
import { lineX, scaleY, pickLabelIndexes } from '@/utils/chartGeometry'

const studentStore = useStudentStore()
const stats = ref(null)
const loading = ref(true)

// ===== 能力成长对比（诊断快照） =====
const history = ref([]) // 诊断快照列表（后端按时间倒序，使用时翻转为升序）
const historyLoading = ref(true)

const dimensions = [
  { key: 'vocabularyScore', label: '词汇', color: '#0e9384' },
  { key: 'grammarScore', label: '语法', color: '#d90429' },
  { key: 'readingScore', label: '阅读', color: '#2557e0' },
  { key: 'listeningScore', label: '听力', color: '#f07a00' },
  { key: 'writingScore', label: '写作', color: '#8338ec' },
  { key: 'speakingScore', label: '口语', color: '#db2777' }
]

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
  const n = Number(v)
  return Number.isFinite(n) ? Math.round(n) : 0
}

// 后端按 diagnosed_at desc 返回，图表 x 轴需要时间升序
const sortedHistory = computed(() => [...history.value].slice().reverse())
const hasReflection = computed(() => sortedHistory.value.some((h) => h.source === 'REFLECTION'))

// 首次诊断 vs 最新：六维差值
const deltaList = computed(() => {
  const snaps = sortedHistory.value
  if (!snaps.length) return []
  const first = snaps[0]
  const latest = snaps[snaps.length - 1]
  return dimensions.map((d) => {
    const a = num(first[d.key])
    const b = num(latest[d.key])
    const diff = b - a
    return {
      key: d.key,
      label: d.label,
      color: d.color,
      first: a,
      latest: b,
      diff,
      trend: diff > 0 ? 'up' : diff < 0 ? 'down' : 'flat'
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
    }))
    return {
      ...d,
      points,
      polyline: points.map((p) => p.x + ',' + p.y).join(' ')
    }
  })
})

const todayStr = computed(() => {
  const d = new Date()
  return (
    d.getFullYear() +
    '-' +
    String(d.getMonth() + 1).padStart(2, '0') +
    '-' +
    String(d.getDate()).padStart(2, '0')
  )
})

const paddedLast7Days = computed(() => {
  if (!stats.value) return []
  const result = []
  const map = {}
  if (stats.value.last7Days) {
    stats.value.last7Days.forEach((d) => {
      map[d.date] = d
    })
  }
  for (let i = 6; i >= 0; i--) {
    const d = new Date()
    d.setDate(d.getDate() - i)
    const key =
      d.getFullYear() +
      '-' +
      String(d.getMonth() + 1).padStart(2, '0') +
      '-' +
      String(d.getDate()).padStart(2, '0')
    result.push(map[key] || { date: key, taskCount: 0, totalDuration: 0 })
  }
  return result
})

function formatDuration(minutes) {
  if (!minutes || minutes === 0) return '0min'
  if (minutes < 60) return minutes + 'min'
  const h = Math.floor(minutes / 60)
  const m = minutes % 60
  return m > 0 ? h + 'h ' + m + 'min' : h + 'h'
}

function formatDayLabel(dateStr) {
  if (!dateStr) return ''
  const weekMap = ['日', '一', '二', '三', '四', '五', '六']
  const d = new Date(dateStr)
  return weekMap[d.getDay()]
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

onMounted(async () => {
  const studentId = studentStore.getUserId
  if (!studentId) {
    loading.value = false
    historyLoading.value = false
    return
  }
  // 学情统计与诊断快照并行加载；快照失败不阻塞报告主体
  learningAPI
    .getStats(studentId)
    .then((res) => {
      stats.value = res
    })
    .catch((e) => console.error('获取学习统计失败:', e))
    .finally(() => {
      loading.value = false
    })
  // 拉满 50 份：保证"首次诊断 vs 最新"差值是真实首末对比（折线 x 轴标签会自动抽稀）
  diagnosisAPI
    .getHistory(studentId, 50)
    .then((res) => {
      history.value = res || []
    })
    .catch((e) => {
      console.error('获取诊断历史失败:', e)
      history.value = []
    })
    .finally(() => {
      historyLoading.value = false
    })
})
</script>

<style scoped lang="scss">
.report-page {
  padding-bottom: 80px;
}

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

.delta-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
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
  grid-template-columns: repeat(7, 1fr);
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
