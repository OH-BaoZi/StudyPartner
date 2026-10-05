<template>
  <div class="points-page">
    <div class="page-wrap">
      <div class="page-head">
        <span class="meeko-eyebrow">POINTS & STREAK</span>
        <h1>积分中心</h1>
        <p>坚持学习，积累积分，续上火花</p>
      </div>

      <div v-if="!userStore.isLoggedIn" class="empty-state">
        <h3>登录后查看您的积分</h3>
        <p>学习攒分，越学越有动力</p>
        <a class="meeko-btn" @click="openLogin">登录 / 注册 →</a>
      </div>

      <template v-else>
        <!-- 积分 & 火花概览 -->
        <div class="overview">
          <div class="overview-card">
            <div class="card-label">累计积分</div>
            <div class="card-value">{{ store.totalPoints }}</div>
          </div>
          <div class="overview-card streak-card">
            <div class="card-label">当前火花</div>
            <div class="card-value">
              <span class="streak-icon">🔥</span>
              {{ store.currentStreak }}
              <span class="streak-unit">天</span>
            </div>
          </div>
          <div class="overview-card">
            <div class="card-label">最长连续</div>
            <div class="card-value">{{ store.maxStreak }}<span class="streak-unit">天</span></div>
          </div>
          <div class="overview-card checkin-card">
            <button
              class="checkin-btn"
              :class="{ 'is-checked': store.hasCheckedIn }"
              :disabled="store.hasCheckedIn"
              @click="handleCheckin"
            >
              <span v-if="checkinLoading">签到中...</span>
              <span v-else-if="store.hasCheckedIn">今日已签到 ✓</span>
              <span v-else>每日签到</span>
            </button>
          </div>
        </div>

        <!-- 火花日历 -->
        <div class="section">
          <div class="section-head">
            <h3>火花日历</h3>
            <p>连续学习天数越多，积分加成越高</p>
          </div>
          <div class="streak-bar">
            <div class="streak-info">
              <span>连续 {{ store.currentStreak }} 天</span>
              <span class="streak-bonus">当前加成 +{{ streakBonus }} 分/任务</span>
            </div>
            <div class="streak-track">
              <div
                v-for="i in 7"
                :key="i"
                class="streak-dot"
                :class="{
                  'is-active': i <= store.currentStreak,
                  'is-today': i === store.currentStreak + 1
                }"
              >
                <span class="dot-inner">{{ i <= store.currentStreak ? '🔥' : i }}</span>
              </div>
            </div>
          </div>
        </div>

        <!-- 积分记录 -->
        <div class="section">
          <div class="section-head">
            <h3>积分记录</h3>
            <p>最近积分变动明细</p>
          </div>
          <div v-if="store.records.length" class="record-list">
            <div v-for="r in store.records" :key="r.id" class="record-row">
              <div class="record-info">
                <span class="record-reason">{{ r.reason }}</span>
                <span class="record-time">{{ formatTime(r.createdAt) }}</span>
              </div>
              <div class="record-type">
                <span class="record-tag" :class="'tag-' + (r.reasonType || 'TASK').toLowerCase()">
                  {{ typeLabel(r.reasonType) }}
                </span>
              </div>
              <span class="record-points" :class="{ 'is-positive': r.points > 0 }">
                {{ r.points > 0 ? '+' : '' }}{{ r.points }}
              </span>
            </div>
          </div>
          <div v-else class="record-empty">
            <p>暂无积分记录，开始学习吧</p>
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useStudentStore } from '@/stores/modules/student'
import { useIncentiveStore } from '@/stores/modules/incentive'
import { useAuth } from '@/composables/useAuth'

const userStore = useStudentStore()
const store = useIncentiveStore()
const { openLogin } = useAuth()
const checkinLoading = ref(false)

const streakBonus = computed(() => Math.floor(store.currentStreak * 1.5))

const typeLabel = (type) => {
  const map = { TASK: '任务', STREAK: '火花', GROUP: '小组', CHECKIN: '签到', BONUS: '奖励' }
  return map[type] || type
}

const formatTime = (t) => {
  if (!t) return ''
  const d = new Date(t)
  return `${d.getMonth() + 1}/${d.getDate()} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

const handleCheckin = async () => {
  checkinLoading.value = true
  try {
    await store.checkin(userStore.getUserId)
    await store.fetchRecords(userStore.getUserId)
  } catch (e) {
    // error handled by interceptor
  } finally {
    checkinLoading.value = false
  }
}

onMounted(() => {
  if (userStore.isLoggedIn) {
    store.fetchPoints(userStore.getUserId)
    store.fetchRecords(userStore.getUserId)
  }
})
</script>

<style scoped lang="scss">
.points-page {
  padding: 80px 24px;
  background: var(--bg-page);
  min-height: calc(100vh - 56px - 80px);
}

.page-wrap {
  max-width: 900px;
  margin: 0 auto;
}

.page-head {
  margin-bottom: 56px;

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

.empty-state {
  text-align: center;
  padding: 80px 20px;
  h3 {
    font-size: var(--fs-h4);
    color: var(--text-1);
    margin: 0 0 12px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
  }
  p {
    color: var(--text-3);
    margin-bottom: 32px;
    font-size: var(--fs-body);
  }
}

/* 概览卡 */
.overview {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 1px;
  background: var(--border-light);
  border: 1px solid var(--border-light);
  margin-bottom: 64px;
}

.overview-card {
  background: var(--bg-page);
  padding: 32px 24px;
  text-align: center;

  .card-label {
    font-size: 11px;
    letter-spacing: 0.15em;
    color: var(--text-3);
    margin-bottom: 12px;
    font-weight: var(--fw-medium);
  }

  .card-value {
    font-size: 42px;
    font-weight: var(--fw-heavy);
    color: var(--text-1);
    letter-spacing: var(--tracking-tight);
    line-height: 1;
    font-variant-numeric: tabular-nums;
  }

  .streak-icon {
    font-size: 32px;
    vertical-align: middle;
  }
  .streak-unit {
    font-size: 14px;
    color: var(--text-3);
    font-weight: var(--fw-medium);
    margin-left: 4px;
  }
}

.checkin-card {
  display: flex;
  align-items: center;
  justify-content: center;
}

.checkin-btn {
  width: 100%;
  padding: 14px 0;
  border: 1px solid var(--text-1);
  background: var(--text-1);
  color: #fff;
  font-size: 14px;
  font-weight: var(--fw-medium);
  cursor: pointer;
  letter-spacing: var(--tracking-tight);
  transition: all 0.2s;

  &:hover:not(:disabled) {
    background: var(--primary);
    border-color: var(--primary);
  }

  &.is-checked {
    background: var(--bg-page);
    color: var(--text-3);
    border-color: var(--border-light);
    cursor: default;
  }

  &:disabled {
    cursor: default;
  }
}

/* 火花日历 */
.section {
  margin-bottom: 64px;
}

.section-head {
  margin-bottom: 28px;

  h3 {
    font-size: 22px;
    color: var(--text-1);
    margin: 0 0 8px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
  }

  p {
    font-size: var(--fs-small);
    color: var(--text-3);
    margin: 0;
  }
}

.streak-bar {
  padding: 32px 0;
  border-top: 1px solid var(--border-light);
  border-bottom: 1px solid var(--border-light);
}

.streak-info {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  margin-bottom: 24px;
  font-size: 15px;
  color: var(--text-1);
  font-weight: var(--fw-medium);

  .streak-bonus {
    font-size: var(--fs-small);
    color: var(--text-3);
  }
}

.streak-track {
  display: flex;
  gap: 16px;
}

.streak-dot {
  flex: 1;
  aspect-ratio: 1;
  max-width: 64px;
  border: 1px solid var(--border-light);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  color: var(--text-4);
  font-weight: var(--fw-medium);
  transition: all 0.2s;

  &.is-active {
    border-color: var(--text-1);
    background: var(--text-1);
    color: #fff;
  }

  &.is-today {
    border-color: var(--text-1);
    border-style: dashed;
  }

  .dot-inner {
    font-size: 18px;
    line-height: 1;
  }
}

/* 积分记录 */
.record-list {
  border-top: 1px solid var(--border-light);
}

.record-row {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 18px 0;
  border-bottom: 1px solid var(--border-light);

  .record-info {
    flex: 1;
    display: flex;
    flex-direction: column;
    gap: 4px;
  }

  .record-reason {
    font-size: 14px;
    color: var(--text-1);
    font-weight: var(--fw-medium);
  }

  .record-time {
    font-size: 12px;
    color: var(--text-3);
  }

  .record-points {
    font-size: 18px;
    font-weight: var(--fw-bold);
    color: var(--text-1);
    font-variant-numeric: tabular-nums;
    letter-spacing: var(--tracking-tight);
    min-width: 48px;
    text-align: right;

    &.is-positive {
      color: var(--text-1);
    }
  }

  .record-tag {
    font-size: 10px;
    letter-spacing: 0.12em;
    padding: 3px 8px;
    border: 1px solid var(--border-light);
    font-weight: var(--fw-medium);
  }

  .tag-task {
    color: var(--text-2);
  }
  .tag-streak {
    color: #f07a00;
    border-color: #f07a00;
  }
  .tag-group {
    color: #2557e0;
    border-color: #2557e0;
  }
  .tag-checkin {
    color: #0e9384;
    border-color: #0e9384;
  }
  .tag-bonus {
    color: #d90429;
    border-color: #d90429;
  }
}

.record-empty {
  padding: 48px 0;
  text-align: center;
  border-top: 1px solid var(--border-light);
  p {
    font-size: var(--fs-link);
    color: var(--text-3);
  }
}

@media (max-width: 768px) {
  .overview {
    grid-template-columns: repeat(2, 1fr);
  }
  .streak-track {
    gap: 8px;
  }
}
</style>
