<template>
  <view class="page-wrap">
    <view class="card">
      <view class="card-title">选择练习</view>
      <view class="text-sub">今天想练哪一项？做完会告诉你错在哪、为什么。</view>

      <view class="entry-list">
        <view
          v-for="item in entries"
          :key="item.key"
          class="entry-item"
          @tap="goEntry(item)"
        >
          <view class="entry-icon" :style="{ background: item.bg, color: item.color }">
            {{ item.icon }}
          </view>
          <view class="entry-body">
            <view class="entry-name">{{ item.name }}</view>
            <view class="entry-desc text-weak">{{ item.desc }}</view>
          </view>
          <view class="entry-arrow">›</view>
        </view>
      </view>
    </view>

    <!-- 错题答疑：AI 辅导的降级入口（个人主体合规叙事） -->
    <view class="card">
      <view class="card-title">做题卡住了？</view>
      <view class="text-sub">
        把你不会的题发过来，老师会一步步引导你想通，而不是直接给答案。
      </view>
      <view class="btn-primary ask-btn" @tap="goTutor">让老师引导我</view>
      <view class="ai-disclaimer">
        解析内容由智能工具生成，仅供参考，请以教材为准
      </view>
    </view>
  </view>
</template>

<script setup>
const entries = [
  {
    key: 'vocabulary',
    name: '单词练习',
    desc: '按你的掌握度安排复习',
    icon: '词',
    bg: 'rgba(43,109,229,0.08)',
    color: '#2b6de5'
  },
  {
    key: 'listening',
    name: '听力精练',
    desc: '真题听力 + AI 出题',
    icon: '听',
    bg: 'rgba(34,160,107,0.10)',
    color: '#22a06b'
  },
  {
    key: 'reading',
    name: '阅读训练',
    desc: '真题阅读 + 逐题解析',
    icon: '读',
    bg: 'rgba(245,165,36,0.12)',
    color: '#f5a524'
  },
  {
    key: 'grammar',
    name: '语法专项',
    desc: '按薄弱语法点出题',
    icon: '法',
    bg: 'rgba(229,72,77,0.10)',
    color: '#e5484d'
  }
]

function goEntry(item) {
  uni.navigateTo({ url: `/pages/task/task?type=${item.key}` })
}

/** 错题答疑 —— 原"AI陪练"，降级为工具内入口 */
function goTutor() {
  uni.navigateTo({ url: '/pages/tutor/tutor' })
}
</script>

<style lang="scss" scoped>
.entry-list {
  margin-top: 24rpx;
}

.entry-item {
  display: flex;
  align-items: center;
  padding: 28rpx 0;
  border-bottom: 2rpx solid var(--color-border);

  &:last-child {
    border-bottom: none;
  }
}

.entry-icon {
  width: 88rpx;
  height: 88rpx;
  border-radius: 24rpx;
  text-align: center;
  line-height: 88rpx;
  font-size: 32rpx;
  font-weight: 600;
  margin-right: 24rpx;
  flex-shrink: 0;
}

.entry-body {
  flex: 1;
  min-width: 0;
}

.entry-name {
  font-size: 30rpx;
  margin-bottom: 8rpx;
}

.entry-arrow {
  color: var(--color-text-weak);
  font-size: 40rpx;
  margin-left: 16rpx;
}

.ask-btn {
  margin-top: 28rpx;
}
</style>
