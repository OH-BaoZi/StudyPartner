<template>
  <!-- 知识图谱：掌握度可视化（薄弱红 / 已掌握绿）
       TODO(10/3): 接 ec-canvas 画关系图 -->
  <view class="page-wrap">
    <view v-if="loading" class="loading-box">正在加载你的知识图谱…</view>

    <view v-else-if="nodes.length === 0" class="empty-state">
      <view class="empty-title">还没有掌握度数据</view>
      <view class="empty-desc">
        完成一次诊断或练习后<br />
        这里会显示你的知识结构
      </view>
      <view class="btn-primary" @tap="goPractice">去练习</view>
    </view>

    <template v-else>
      <view class="card">
        <view class="card-title">我的知识结构</view>
        <view class="text-sub">
          红色是还没掌握的知识点，绿色是已经拿下的
        </view>
        <view class="chart-slot">
          <view class="chart-placeholder">关系图待接入（ec-canvas）</view>
        </view>
      </view>

      <view class="card">
        <view class="card-title">知识点掌握度</view>
        <view v-for="(node, i) in nodes" :key="i" class="node-row">
          <view class="node-dot" :class="dotClass(node)"></view>
          <view class="node-name">{{ node.name || node.knowledgeName || node.title }}</view>
          <view class="node-score">{{ masteryOf(node) }}%</view>
        </view>
      </view>
    </template>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import knowledgeGraphAPI from '@/api/modules/knowledgeGraph'
import { getStudentId, redirectToLogin } from '@/utils/auth'

const loading = ref(true)
const raw = ref([])

const nodes = computed(() => {
  const d = raw.value
  if (Array.isArray(d)) return d
  if (d && Array.isArray(d.nodes)) return d.nodes
  return []
})

async function load() {
  const studentId = getStudentId()
  if (!studentId) return redirectToLogin()

  loading.value = true
  try {
    raw.value = await knowledgeGraphAPI.mastery(studentId)
  } catch (e) {
    raw.value = []
  } finally {
    loading.value = false
  }
}

onShow(load)

function masteryOf(node) {
  const v = node.mastery ?? node.masteryLevel ?? node.score ?? 0
  return Math.round(Number(v) || 0)
}

function dotClass(node) {
  const v = masteryOf(node)
  if (v >= 80) return 'is-good'
  if (v >= 50) return 'is-mid'
  return 'is-weak'
}

function goPractice() {
  uni.switchTab({ url: '/pages/practice/practice' })
}
</script>

<style lang="scss" scoped>
.chart-slot {
  height: 460rpx;
  margin-top: 24rpx;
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

.node-row {
  display: flex;
  align-items: center;
  padding: 22rpx 0;
  border-bottom: 2rpx solid var(--color-border);

  &:last-child {
    border-bottom: none;
  }
}

.node-dot {
  width: 20rpx;
  height: 20rpx;
  border-radius: 50%;
  margin-right: 20rpx;
  flex-shrink: 0;

  &.is-good {
    background: var(--color-success);
  }
  &.is-mid {
    background: var(--color-warning);
  }
  &.is-weak {
    background: var(--color-danger);
  }
}

.node-name {
  flex: 1;
  font-size: 28rpx;
}

.node-score {
  font-size: 26rpx;
  font-weight: 600;
  color: var(--color-text-sub);
}
</style>
