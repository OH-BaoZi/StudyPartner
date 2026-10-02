<template>
  <view class="page-wrap">
    <!-- ========== 1. 加载态：AI 等待必须有过程感，不能白屏干等 ========== -->
    <view v-if="loading" class="loading-box">
      <view class="dot-loading">
        <view class="dot"></view>
        <view class="dot"></view>
        <view class="dot"></view>
      </view>
      <view class="loading-text">正在加载你的学情…</view>
    </view>

    <!-- ========== 2. 错误态：友好兜底 + 可重试 ========== -->
    <view v-else-if="error" class="empty-state">
      <view class="empty-title">没能加载成功</view>
      <view class="empty-desc">{{ error }}</view>
      <view class="btn-primary is-plain retry-btn" @tap="loadAll">重新加载</view>
    </view>

    <!-- ========== 3. 空态：新用户引导（冷启动，2-3 步说清怎么走） ========== -->
    <view v-else-if="!profile" class="empty-state">
      <view class="empty-title">先花 3 分钟，让 AI 认识你</view>
      <view class="empty-desc">
        通过几个问题，测出你的六维英语水平<br />
        之后的学习计划都会照你的弱点来排
      </view>
      <view class="btn-primary" @tap="goDiagnosis">开始学情诊断</view>
    </view>

    <!-- ========== 4. 正常态：一屏见"今天学什么 + 我哪里弱" ========== -->
    <template v-else>
      <!-- 欢迎 + 今日概览 -->
      <view class="card hero-card">
        <view class="hero-greet">{{ greeting }}，{{ nickname }}</view>
        <view class="hero-target">
          目标：{{ profile.examType || '四六级' }} · 目标分 {{ profile.targetScore || '待定' }}
        </view>
      </view>

      <!-- 今日任务卡 -->
      <view class="card">
        <view class="card-title">今日任务</view>

        <view v-if="todayTasks.length === 0" class="inline-empty">
          <text class="text-sub">今天还没有安排任务</text>
          <view class="mini-link" @tap="goPlan">去生成学习计划 ›</view>
        </view>

        <view
          v-for="(task, i) in todayTasks"
          :key="i"
          class="task-item"
          @tap="goTask(task)"
        >
          <view class="task-main">
            <view class="task-name">{{ task.title || task.name || '学习任务' }}</view>
            <view class="task-meta text-weak">
              {{ task.type || task.sectionType || '练习' }}
              <text v-if="task.duration"> · {{ task.duration }} 分钟</text>
            </view>
          </view>
          <view class="task-badge" :class="statusClass(task)">{{ statusText(task) }}</view>
        </view>
      </view>

      <!-- 六维学情速览 -->
      <view class="card">
        <view class="card-title">我的学情</view>
        <view class="dim-list">
          <view v-for="dim in dims" :key="dim.key" class="dim-row">
            <view class="dim-left">
              <text class="dim-name">{{ dim.label }}</text>
              <text v-if="dim.isWeak" class="dim-weak-tag">薄弱</text>
            </view>
            <view class="dim-bar">
              <view
                class="dim-bar-fill"
                :class="{ 'is-weak': dim.isWeak }"
                :style="{ width: dim.value + '%' }"
              ></view>
            </view>
            <text class="dim-score">{{ dim.value }}</text>
          </view>
        </view>

        <view class="mini-link" @tap="goProfile">查看完整画像与知识图谱 ›</view>
      </view>

      <!-- 快捷入口 -->
      <view class="card">
        <view class="card-title">快捷入口</view>
        <view class="quick-grid">
          <view class="quick-item" @tap="goPractice">
            <view class="quick-icon">练</view>
            <view class="quick-label">刷题练习</view>
          </view>
          <view class="quick-item" @tap="goDiagnosis">
            <view class="quick-icon">测</view>
            <view class="quick-label">重新诊断</view>
          </view>
          <view class="quick-item" @tap="goPlan">
            <view class="quick-icon">划</view>
            <view class="quick-label">学习计划</view>
          </view>
          <view class="quick-item" @tap="goProfile">
            <view class="quick-icon">图</view>
            <view class="quick-label">知识图谱</view>
          </view>
        </view>
      </view>
    </template>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import planAPI from '@/api/modules/plan'
import diagnosisAPI from '@/api/modules/diagnosis'
import { getStudentId, getToken, getUser, redirectToLogin } from '@/utils/auth'

const loading = ref(true)
const error = ref('')
const profile = ref(null)
const todayTasks = ref([])

const nickname = computed(() => {
  const u = getUser()
  return (u && (u.nickname || u.username)) || '同学'
})

const greeting = computed(() => {
  const h = new Date().getHours()
  if (h < 6) return '夜深了'
  if (h < 11) return '早上好'
  if (h < 14) return '中午好'
  if (h < 18) return '下午好'
  return '晚上好'
})

/** 六维雷达的数据源，薄弱项高亮（对应手册"知识图谱掌握度可视化"） */
const dims = computed(() => {
  const p = profile.value
  if (!p) return []
  const weakText = p.weaknesses || ''
  const items = [
    { key: 'vocabulary', label: '词汇', value: p.vocabularyScore },
    { key: 'grammar', label: '语法', value: p.grammarScore },
    { key: 'reading', label: '阅读', value: p.readingScore },
    { key: 'listening', label: '听力', value: p.listeningScore },
    { key: 'writing', label: '写作', value: p.writingScore },
    { key: 'speaking', label: '口语', value: p.speakingScore }
  ]
  return items.map((it) => {
    const v = Number(it.value) || 0
    return {
      ...it,
      value: v,
      // 分值低于 60 或出现在薄弱项文本里，都标记为薄弱
      isWeak: v > 0 && v < 60 ? true : weakText.includes(it.label)
    }
  })
})

async function loadAll() {
  if (!getToken()) {
    return redirectToLogin()
  }

  const studentId = getStudentId()
  if (!studentId) {
    // 有 token 但没 studentId，说明存储被清过，重新登录
    return redirectToLogin()
  }

  loading.value = true
  error.value = ''

  try {
    // 画像和今日任务并行请求；画像 404/空说明是新用户，走空态
    const [profileRes, todayRes] = await Promise.allSettled([
      diagnosisAPI.profile(studentId),
      planAPI.today(studentId)
    ])

    if (profileRes.status === 'fulfilled') {
      profile.value = profileRes.value || null
    } else {
      profile.value = null
    }

    if (todayRes.status === 'fulfilled') {
      const d = todayRes.value
      todayTasks.value = Array.isArray(d) ? d : (d && d.tasks) || []
    } else {
      todayTasks.value = []
    }

    // 两个都失败才算真的错误态（避免新用户被误判为加载失败）
    if (profileRes.status === 'rejected' && todayRes.status === 'rejected') {
      error.value = '请检查网络后重试，或确认后端服务已启动'
    }
  } catch (e) {
    error.value = e.message || '加载失败'
  } finally {
    loading.value = false
  }
}

// onShow 而非 onLoad：从练习页返回时能刷新进度
onShow(loadAll)

function statusText(task) {
  const s = task.status || task.taskStatus
  if (s === 'completed' || s === 'DONE') return '已完成'
  if (s === 'in_progress' || s === 'DOING') return '进行中'
  return '去完成'
}

function statusClass(task) {
  const s = task.status || task.taskStatus
  if (s === 'completed' || s === 'DONE') return 'is-done'
  if (s === 'in_progress' || s === 'DOING') return 'is-doing'
  return 'is-todo'
}

function goDiagnosis() {
  uni.navigateTo({ url: '/pages/diagnosis/chat' })
}

function goPlan() {
  uni.switchTab({ url: '/pages/plan/plan' })
}

function goPractice() {
  uni.switchTab({ url: '/pages/practice/practice' })
}

function goProfile() {
  uni.switchTab({ url: '/pages/profile/profile' })
}

function goTask(task) {
  const id = task.taskId || task.id
  uni.navigateTo({ url: `/pages/task/task?id=${id || ''}` })
}
</script>

<style lang="scss" scoped>
.hero-card {
  background: linear-gradient(135deg, #2b6de5 0%, #4a8bf5 100%);
  color: #fff;

  .hero-greet {
    font-size: 40rpx;
    font-weight: 600;
    margin-bottom: 12rpx;
  }

  .hero-target {
    font-size: 26rpx;
    opacity: 0.9;
  }
}

.task-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 24rpx 0;
  border-bottom: 2rpx solid var(--color-border);

  &:last-child {
    border-bottom: none;
  }

  .task-name {
    font-size: 30rpx;
    margin-bottom: 8rpx;
  }

  .task-badge {
    font-size: 24rpx;
    padding: 8rpx 20rpx;
    border-radius: 100rpx;
    white-space: nowrap;

    &.is-todo {
      background: rgba(43, 109, 229, 0.1);
      color: var(--color-primary);
    }
    &.is-doing {
      background: rgba(245, 165, 36, 0.12);
      color: var(--color-warning);
    }
    &.is-done {
      background: rgba(34, 160, 107, 0.12);
      color: var(--color-success);
    }
  }
}

.inline-empty {
  padding: 24rpx 0;
}

.dim-row {
  display: flex;
  align-items: center;
  margin-bottom: 24rpx;

  &:last-of-type {
    margin-bottom: 8rpx;
  }

  .dim-left {
    width: 130rpx;
    display: flex;
    align-items: center;
  }

  .dim-name {
    font-size: 26rpx;
    color: var(--color-text-sub);
  }

  .dim-weak-tag {
    font-size: 20rpx;
    color: var(--color-danger);
    background: rgba(229, 72, 77, 0.1);
    padding: 2rpx 10rpx;
    border-radius: 6rpx;
    margin-left: 8rpx;
  }

  .dim-bar {
    flex: 1;
    height: 16rpx;
    background: var(--color-bg);
    border-radius: 100rpx;
    overflow: hidden;
    margin: 0 20rpx;
  }

  .dim-bar-fill {
    height: 100%;
    background: var(--color-primary);
    border-radius: 100rpx;
    transition: width 0.4s ease;

    &.is-weak {
      background: var(--color-danger);
    }
  }

  .dim-score {
    width: 60rpx;
    text-align: right;
    font-size: 26rpx;
    font-weight: 600;
  }
}

.quick-grid {
  display: flex;
  flex-wrap: wrap;
}

.quick-item {
  width: 25%;
  text-align: center;

  .quick-icon {
    width: 88rpx;
    height: 88rpx;
    margin: 0 auto 12rpx;
    border-radius: 24rpx;
    background: rgba(43, 109, 229, 0.08);
    color: var(--color-primary);
    font-size: 32rpx;
    line-height: 88rpx;
  }

  .quick-label {
    font-size: 24rpx;
    color: var(--color-text-sub);
  }
}

.mini-link {
  font-size: 26rpx;
  color: var(--color-primary);
  margin-top: 16rpx;
}

.retry-btn {
  display: inline-block;
  padding: 0 60rpx;
}

/* 三点跳动动效 —— 给 AI 等待一个"过程感" */
.dot-loading {
  display: flex;
  justify-content: center;
  margin-bottom: 24rpx;

  .dot {
    width: 16rpx;
    height: 16rpx;
    margin: 0 8rpx;
    border-radius: 50%;
    background: var(--color-primary);
    animation: dotBounce 1.4s infinite ease-in-out both;

    &:nth-child(1) {
      animation-delay: -0.32s;
    }
    &:nth-child(2) {
      animation-delay: -0.16s;
    }
  }
}

.loading-text {
  font-size: 26rpx;
  color: var(--color-text-sub);
}

@keyframes dotBounce {
  0%,
  80%,
  100% {
    transform: scale(0.5);
    opacity: 0.4;
  }
  40% {
    transform: scale(1);
    opacity: 1;
  }
}
</style>
