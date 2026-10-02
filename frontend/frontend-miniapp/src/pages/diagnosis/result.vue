<template>
  <!-- 六维雷达图
       TODO(9/26): 接入 ec-canvas（ECharts 小程序版）渲染雷达图 -->
  <view class="page-wrap">
    <view v-if="loading" class="loading-box">正在生成你的学情画像…</view>

    <view v-else-if="!profile" class="empty-state">
      <view class="empty-title">还没有学情数据</view>
      <view class="empty-desc">先完成一次学情诊断，才能看到六维画像</view>
      <view class="btn-primary" @tap="goDiagnosis">去诊断</view>
    </view>

    <template v-else>
      <view class="card">
        <view class="card-title">我的六维画像</view>
        <view class="chart-slot">
          <!-- ec-canvas 占位：先保证数据结构跑通，图表后接 -->
          <view class="chart-placeholder">雷达图待接入（ec-canvas）</view>
        </view>
      </view>

      <view class="card">
        <view class="card-title">分数明细</view>
        <view v-for="dim in dims" :key="dim.key" class="dim-row">
          <text class="dim-name">{{ dim.label }}</text>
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

      <view class="card">
        <view class="card-title">诊断结论</view>
        <view class="text-sub">
          <view>薄弱项：{{ profile.weaknesses || '暂无' }}</view>
          <view class="mt">优势项：{{ profile.strengths || '暂无' }}</view>
        </view>
        <view class="ai-disclaimer">
          诊断结果由智能工具生成，仅供参考，请以实际学习情况为准
        </view>
      </view>

      <view class="btn-primary" @tap="goPlan">按这个结果生成学习计划</view>
    </template>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import diagnosisAPI from '@/api/modules/diagnosis'
import { getStudentId, redirectToLogin } from '@/utils/auth'

const loading = ref(true)
const profile = ref(null)

const dims = computed(() => {
  const p = profile.value
  if (!p) return []
  const weakText = p.weaknesses || ''
  return [
    { key: 'vocabulary', label: '词汇', value: Number(p.vocabularyScore) || 0 },
    { key: 'grammar', label: '语法', value: Number(p.grammarScore) || 0 },
    { key: 'reading', label: '阅读', value: Number(p.readingScore) || 0 },
    { key: 'listening', label: '听力', value: Number(p.listeningScore) || 0 },
    { key: 'writing', label: '写作', value: Number(p.writingScore) || 0 },
    { key: 'speaking', label: '口语', value: Number(p.speakingScore) || 0 }
  ].map((it) => ({
    ...it,
    isWeak: it.value > 0 && it.value < 60 ? true : weakText.includes(it.label)
  }))
})

async function load() {
  const studentId = getStudentId()
  if (!studentId) return redirectToLogin()

  loading.value = true
  try {
    profile.value = await diagnosisAPI.profile(studentId)
  } catch (e) {
    profile.value = null
  } finally {
    loading.value = false
  }
}

onShow(load)

function goDiagnosis() {
  uni.navigateTo({ url: '/pages/diagnosis/chat' })
}

function goPlan() {
  uni.switchTab({ url: '/pages/plan/plan' })
}
</script>

<style lang="scss" scoped>
.chart-slot {
  height: 460rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--color-bg);
  border-radius: 16rpx;
}

.chart-placeholder {
  font-size: 26rpx;
  color: var(--color-text-weak);
}

.dim-row {
  display: flex;
  align-items: center;
  margin-bottom: 24rpx;

  .dim-name {
    width: 100rpx;
    font-size: 26rpx;
    color: var(--color-text-sub);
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

.mt {
  margin-top: 12rpx;
}
</style>
