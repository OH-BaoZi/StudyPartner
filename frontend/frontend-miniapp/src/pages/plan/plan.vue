<template>
  <view class="page-wrap">
    <view v-if="loading" class="loading-box">正在加载你的学习计划…</view>

    <view v-else-if="!plan" class="empty-state">
      <view class="empty-title">还没有学习计划</view>
      <view class="empty-desc">
        先完成学情诊断，AI 会照你的弱点<br />
        排一份真正适合你的计划
      </view>
      <view class="btn-primary" @tap="goDiagnosis">去诊断</view>
    </view>

    <template v-else>
      <view class="card">
        <view class="card-title">{{ plan.title || plan.planName || '我的学习计划' }}</view>
        <view class="text-sub">
          {{ plan.startDate || '—' }} 至 {{ plan.endDate || '—' }}
        </view>
        <view class="progress-row">
          <view class="progress-bar">
            <view class="progress-fill" :style="{ width: progress + '%' }"></view>
          </view>
          <text class="progress-num">{{ progress }}%</text>
        </view>
      </view>

      <view class="card">
        <view class="card-title">计划内容</view>
        <view v-if="sections.length === 0" class="inline-empty text-sub">
          计划内容还在生成中
        </view>
        <view v-for="(sec, i) in sections" :key="i" class="sec-item">
          <view class="sec-name">{{ sec.title || sec.name || `阶段 ${i + 1}` }}</view>
          <view class="text-weak sec-desc">{{ sec.description || sec.content || '' }}</view>
        </view>
      </view>

      <!-- 反思循环的可见结果（创新点） -->
      <view class="card">
        <view class="card-title">计划需要调整吗</view>
        <view class="text-sub">
          根据你最近的学习情况，可以让 AI 重新排一次计划。
        </view>
        <view class="btn-primary is-plain adjust-btn" @tap="onAdjustByAI">
          让 AI 重新调整计划
        </view>
      </view>
    </template>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import planAPI from '@/api/modules/plan'
import { getStudentId, redirectToLogin } from '@/utils/auth'

const loading = ref(true)
const plan = ref(null)
const sections = ref([])

const progress = computed(() => {
  const p = plan.value
  if (!p) return 0
  const v = p.progress ?? p.progressPercent ?? 0
  return Math.max(0, Math.min(100, Math.round(Number(v) || 0)))
})

async function load() {
  const studentId = getStudentId()
  if (!studentId) return redirectToLogin()

  loading.value = true
  try {
    const data = await planAPI.learningPlan(studentId)
    if (Array.isArray(data)) {
      plan.value = data[0] || null
    } else {
      plan.value = data || null
    }

    if (plan.value) {
      const planId = plan.value.planId || plan.value.id
      try {
        const secs = await planAPI.sections(planId)
        sections.value = Array.isArray(secs) ? secs : (secs && secs.sections) || []
      } catch (e) {
        sections.value = []
      }
    }
  } catch (e) {
    plan.value = null
  } finally {
    loading.value = false
  }
}

onShow(load)

function goDiagnosis() {
  uni.navigateTo({ url: '/pages/diagnosis/chat' })
}

async function onAdjustByAI() {
  const planId = plan.value.planId || plan.value.id
  if (!planId) return
  uni.showLoading({ title: 'AI 正在重新排…', mask: true })
  try {
    await planAPI.adjustByAI(planId, {})
    uni.hideLoading()
    uni.showToast({ title: '计划已更新', icon: 'success' })
    load()
  } catch (e) {
    uni.hideLoading()
  }
}
</script>

<style lang="scss" scoped>
.progress-row {
  display: flex;
  align-items: center;
  margin-top: 24rpx;
}

.progress-bar {
  flex: 1;
  height: 16rpx;
  background: var(--color-bg);
  border-radius: 100rpx;
  overflow: hidden;
  margin-right: 20rpx;
}

.progress-fill {
  height: 100%;
  background: var(--color-primary);
  border-radius: 100rpx;
  transition: width 0.4s ease;
}

.progress-num {
  font-size: 26rpx;
  font-weight: 600;
  color: var(--color-primary);
  width: 70rpx;
  text-align: right;
}

.sec-item {
  padding: 20rpx 0;
  border-bottom: 2rpx solid var(--color-border);

  &:last-child {
    border-bottom: none;
  }
}

.sec-name {
  font-size: 30rpx;
  margin-bottom: 8rpx;
}

.sec-desc {
  line-height: 1.5;
}

.adjust-btn {
  margin-top: 28rpx;
}
</style>
