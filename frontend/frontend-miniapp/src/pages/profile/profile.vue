<template>
  <view class="page-wrap">
    <view class="card user-card">
      <view class="avatar">{{ avatarText }}</view>
      <view class="user-info">
        <view class="user-name">{{ nickname }}</view>
        <view class="text-weak">{{ profile && profile.examType ? profile.examType : '未设置考试类型' }}</view>
      </view>
    </view>

    <view class="card">
      <view class="card-title">我的学习</view>
      <view class="menu-item" @tap="goResult">
        <text>六维学情画像</text>
        <text class="menu-arrow">›</text>
      </view>
      <view class="menu-item" @tap="goGraph">
        <text>知识图谱</text>
        <text class="menu-arrow">›</text>
      </view>
      <view class="menu-item" @tap="goDiagnosis">
        <text>重新做学情诊断</text>
        <text class="menu-arrow">›</text>
      </view>
    </view>

    <view class="card">
      <view class="card-title">设置</view>
      <view class="menu-item" @tap="onAbout">
        <text>关于本工具</text>
        <text class="menu-arrow">›</text>
      </view>
      <view class="menu-item danger" @tap="onLogout">
        <text>退出登录</text>
        <text class="menu-arrow">›</text>
      </view>
    </view>

    <view class="footer-weak">
      学习建议由智能工具生成，仅供参考，请以教材为准
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import diagnosisAPI from '@/api/modules/diagnosis'
import { getStudentId, getUser, removeToken } from '@/utils/auth'

const profile = ref(null)

const nickname = computed(() => {
  const u = getUser()
  return (u && (u.nickname || u.username)) || '同学'
})

const avatarText = computed(() => nickname.value.charAt(0))

async function loadProfile() {
  const studentId = getStudentId()
  if (!studentId) return
  try {
    profile.value = await diagnosisAPI.profile(studentId)
  } catch (e) {
    profile.value = null
  }
}

onShow(loadProfile)

function goResult() {
  uni.navigateTo({ url: '/pages/diagnosis/result' })
}

function goGraph() {
  uni.navigateTo({ url: '/pages/graph/graph' })
}

function goDiagnosis() {
  uni.navigateTo({ url: '/pages/diagnosis/chat' })
}

function onAbout() {
  uni.showModal({
    title: '关于',
    content: '为备考四六级的大学生提供个性化学习计划与错题解析的学习工具。\n\n学习建议由智能工具生成，仅供参考。',
    showCancel: false
  })
}

function onLogout() {
  uni.showModal({
    title: '提示',
    content: '确定要退出登录吗？',
    success: (res) => {
      if (res.confirm) {
        removeToken()
        uni.reLaunch({ url: '/pages/login/login' })
      }
    }
  })
}
</script>

<style lang="scss" scoped>
.user-card {
  display: flex;
  align-items: center;
}

.avatar {
  width: 112rpx;
  height: 112rpx;
  border-radius: 50%;
  background: var(--color-primary);
  color: #fff;
  font-size: 44rpx;
  text-align: center;
  line-height: 112rpx;
  margin-right: 28rpx;
  flex-shrink: 0;
}

.user-name {
  font-size: 34rpx;
  font-weight: 600;
  margin-bottom: 8rpx;
}

.menu-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 28rpx 0;
  font-size: 30rpx;
  border-bottom: 2rpx solid var(--color-border);

  &:last-child {
    border-bottom: none;
  }

  &.danger {
    color: var(--color-danger);
  }
}

.menu-arrow {
  color: var(--color-text-weak);
  font-size: 36rpx;
}

.footer-weak {
  text-align: center;
  font-size: 22rpx;
  color: var(--color-text-weak);
  line-height: 1.6;
  padding: 20rpx 40rpx 40rpx;
}
</style>
