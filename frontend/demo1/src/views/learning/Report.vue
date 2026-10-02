<template>
  <div class="report-page tasks-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">LEARNING REPORT</span>
        <h1>学习报告</h1>
        <p>追踪你的学习数据，看清进步轨迹</p>
      </div>

      <div v-if="loading" class="loading-state">加载中...</div>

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
        <section class="type-section animate-fade-up" v-if="stats.typeBreakdown && stats.typeBreakdown.length">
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
        <section class="daily-section animate-fade-up" v-if="stats.last7Days && stats.last7Days.length">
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
        <section class="weekly-section animate-fade-up" v-if="stats.weeklyTrend && stats.weeklyTrend.length">
          <span class="meeko-eyebrow">WEEKLY TREND</span>
          <div class="weekly-chart">
            <div
              v-for="w in stats.weeklyTrend"
              :key="w.week"
              class="weekly-bar-group"
            >
              <div class="bar-stack">
                <div
                  class="bar-fill"
                  :style="{ height: Math.max(4, w.avgScore) + '%' }"
                ></div>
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

const studentStore = useStudentStore()
const stats = ref(null)
const loading = ref(true)

const todayStr = computed(() => {
  const d = new Date()
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0')
})

const paddedLast7Days = computed(() => {
  if (!stats.value) return []
  const result = []
  const map = {}
  if (stats.value.last7Days) {
    stats.value.last7Days.forEach(d => { map[d.date] = d })
  }
  for (let i = 6; i >= 0; i--) {
    const d = new Date()
    d.setDate(d.getDate() - i)
    const key = d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0')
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
    return
  }
  try {
    const res = await learningAPI.getStats(studentId)
    stats.value = res
  } catch (e) {
    console.error('获取学习统计失败:', e)
  } finally {
    loading.value = false
  }
})
</script>

<style scoped lang="scss">
.report-page {
  padding-bottom: 80px;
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
  .unit { font-size: 16px; font-weight: 400; margin-left: 2px; }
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
    .daily-date { font-weight: 700; color: var(--text-1); }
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
  p { color: var(--text-3); margin-bottom: 20px; }
}

.loading-state {
  text-align: center;
  padding: 60px 0;
  color: var(--text-3);
}
</style>