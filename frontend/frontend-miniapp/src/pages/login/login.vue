<template>
  <view class="login-page">
    <!-- 产品定位：一句话说清为谁解决什么问题（手册 P1） -->
    <view class="brand">
      <view class="brand-logo">伴</view>
      <view class="brand-name">AI伴学助手</view>
      <view class="brand-desc">为备考四六级的你，提供一位记得你弱点的学习助手</view>
    </view>

    <view class="card login-card">
      <view class="card-title">登录</view>

      <view class="field">
        <input
          v-model="form.username"
          class="field-input"
          placeholder="请输入用户名"
          placeholder-class="field-ph"
        />
      </view>

      <view class="field">
        <input
          v-model="form.password"
          class="field-input"
          password
          placeholder="请输入密码"
          placeholder-class="field-ph"
          @confirm="onLogin"
        />
      </view>

      <view
        class="btn-primary login-btn"
        :class="{ 'is-disabled': loading }"
        @tap="onLogin"
      >
        {{ loading ? '登录中…' : '登录' }}
      </view>

      <view class="tip-row" @tap="onWechatLogin">
        <text class="tip-link">使用微信一键登录（待接入）</text>
      </view>
    </view>

    <view class="footer-weak">
      登录即表示同意《用户协议》与《隐私保护指引》
    </view>
  </view>
</template>

<script setup>
import { reactive, ref } from 'vue'
import studentAPI from '@/api/modules/student'
import { setToken, setUser, getToken } from '@/utils/auth'

const form = reactive({
  username: '',
  password: ''
})
const loading = ref(false)

// 已登录直接进首页，避免用户重复登录
if (getToken()) {
  uni.switchTab({ url: '/pages/index/index' })
}

async function onLogin() {
  if (loading.value) return

  if (!form.username.trim()) {
    return uni.showToast({ title: '请输入用户名', icon: 'none' })
  }
  if (!form.password) {
    return uni.showToast({ title: '请输入密码', icon: 'none' })
  }

  loading.value = true
  try {
    // 后端返回 { id, username, nickname, avatarUrl, token, ... }
    const data = await studentAPI.login({
      username: form.username.trim(),
      password: form.password
    })

    if (!data || !data.token) {
      throw new Error('登录响应缺少 token')
    }

    setToken(data.token)
    setUser(data)

    uni.showToast({ title: '登录成功', icon: 'success' })
    setTimeout(() => {
      uni.switchTab({ url: '/pages/index/index' })
    }, 600)
  } catch (e) {
    // request.js 已弹出错误提示，这里只需兜底日志
    console.error('[login] 失败:', e)
  } finally {
    loading.value = false
  }
}

function onWechatLogin() {
  // TODO(9/23): 后端实现 /api/student/wx-login 后启用
  // 流程：uni.login() 拿 code → studentAPI.wxLogin({ code }) → 存 token
  uni.showToast({ title: '微信一键登录待接入', icon: 'none' })
}
</script>

<style lang="scss" scoped>
.login-page {
  min-height: 100vh;
  padding: 120rpx 48rpx 60rpx;
  box-sizing: border-box;
  background: linear-gradient(180deg, #eef4ff 0%, var(--color-bg) 40%);
}

.brand {
  text-align: center;
  margin-bottom: 80rpx;

  .brand-logo {
    width: 128rpx;
    height: 128rpx;
    margin: 0 auto 28rpx;
    border-radius: 32rpx;
    background: var(--color-primary);
    color: #fff;
    font-size: 56rpx;
    font-weight: 600;
    line-height: 128rpx;
    text-align: center;
  }

  .brand-name {
    font-size: 44rpx;
    font-weight: 600;
    margin-bottom: 16rpx;
  }

  .brand-desc {
    font-size: 26rpx;
    color: var(--color-text-sub);
    line-height: 1.6;
    padding: 0 40rpx;
  }
}

.login-card {
  padding: 40rpx 32rpx;
}

.field {
  margin-bottom: 28rpx;

  .field-input {
    height: 92rpx;
    background: var(--color-bg);
    border-radius: 16rpx;
    padding: 0 28rpx;
    font-size: 30rpx;
    box-sizing: border-box;
  }
}

.field-ph {
  color: var(--color-text-weak);
  font-size: 28rpx;
}

.login-btn {
  margin-top: 16rpx;
}

.tip-row {
  text-align: center;
  margin-top: 32rpx;
}

.tip-link {
  font-size: 26rpx;
  color: var(--color-primary);
}

.footer-weak {
  position: fixed;
  bottom: 48rpx;
  left: 0;
  right: 0;
  text-align: center;
  font-size: 22rpx;
  color: var(--color-text-weak);
}
</style>
