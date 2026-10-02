<template>
  <!-- 引导式对话诊断（聊天气泡式，不是表单）
       TODO(9/25): 接 /api/diagonsis/chat/start 与 /chat/answer -->
  <view class="diag-page">
    <view class="diag-header">
      <view class="diag-title">学情诊断</view>
      <view class="diag-sub">回答几个问题，测出你的六维英语水平</view>
      <view class="diag-progress" v-if="total > 0">
        第 {{ step }} / {{ total }} 题
      </view>
    </view>

    <scroll-view class="msg-list" scroll-y :scroll-into-view="scrollTo">
      <view v-for="(msg, i) in messages" :id="'m' + i" :key="i" class="msg-row" :class="msg.role">
        <view class="bubble" :class="msg.role === 'user' ? 'bubble-user' : 'bubble-ai'">
          <text>{{ msg.content }}</text>
        </view>
      </view>
      <view v-if="loading" class="msg-row ai">
        <view class="bubble bubble-ai is-thinking">正在分析你的回答…</view>
      </view>
      <view id="m-bottom" style="height: 20rpx"></view>
    </scroll-view>

    <view class="input-bar">
      <input
        v-model="draft"
        class="input-box"
        placeholder="输入你的回答…"
        placeholder-class="input-ph"
        confirm-type="send"
        @confirm="onAnswer"
      />
      <view class="send-btn" :class="{ 'is-disabled': loading }" @tap="onAnswer">回答</view>
    </view>
  </view>
</template>

<script setup>
import { nextTick, onMounted, ref } from 'vue'
import diagnosisAPI from '@/api/modules/diagnosis'
import { getStudentId, getToken, redirectToLogin } from '@/utils/auth'

const messages = ref([])
const draft = ref('')
const loading = ref(false)
const step = ref(0)
const total = ref(0)
const scrollTo = ref('')
const sessionId = ref('')

onMounted(start)

async function start() {
  if (!getToken()) return redirectToLogin()

  loading.value = true
  try {
    const res = await diagnosisAPI.chatStart({ studentId: getStudentId() })
    if (res && res.sessionId) sessionId.value = res.sessionId
    if (res && res.total) total.value = res.total
    messages.value.push({
      role: 'ai',
      content: (res && (res.content || res.question)) || '我们开始吧：你目前的英语水平大概是什么程度？'
    })
  } catch (e) {
    messages.value.push({
      role: 'ai',
      content: '诊断服务暂时不可用，请稍后重试。'
    })
  } finally {
    loading.value = false
    scrollToBottom()
  }
}

async function onAnswer() {
  const text = draft.value.trim()
  if (!text || loading.value) return

  messages.value.push({ role: 'user', content: text })
  draft.value = ''
  loading.value = true
  scrollToBottom()

  try {
    const res = await diagnosisAPI.chatAnswer({
      studentId: getStudentId(),
      sessionId: sessionId.value,
      content: text
    })

    step.value += 1
    if (res && res.finished) {
      // 诊断完成 → 跳六维雷达图
      uni.redirectTo({ url: '/pages/diagnosis/result' })
      return
    }

    messages.value.push({
      role: 'ai',
      content: (res && (res.content || res.question)) || '继续说说看？'
    })
  } catch (e) {
    messages.value.push({ role: 'ai', content: '刚才没听清，能再说一次吗？' })
  } finally {
    loading.value = false
    scrollToBottom()
  }
}

function scrollToBottom() {
  nextTick(() => {
    scrollTo.value = 'm-bottom'
  })
}
</script>

<style lang="scss" scoped>
.diag-page {
  display: flex;
  flex-direction: column;
  height: 100vh;
  background: var(--color-bg);
}

.diag-header {
  padding: 32rpx;
  background: #fff;
  border-bottom: 2rpx solid var(--color-border);

  .diag-title {
    font-size: 34rpx;
    font-weight: 600;
    margin-bottom: 8rpx;
  }

  .diag-sub {
    font-size: 24rpx;
    color: var(--color-text-sub);
  }

  .diag-progress {
    margin-top: 12rpx;
    font-size: 22rpx;
    color: var(--color-primary);
  }
}

.msg-list {
  flex: 1;
  padding: 24rpx;
  box-sizing: border-box;
}

.msg-row {
  display: flex;
  margin-bottom: 24rpx;

  &.user {
    justify-content: flex-end;
  }
  &.ai {
    justify-content: flex-start;
  }
}

.bubble {
  max-width: 76%;
  padding: 24rpx 28rpx;
  border-radius: 20rpx;
  font-size: 28rpx;
  line-height: 1.6;
  word-break: break-all;
}

.bubble-user {
  background: var(--color-primary);
  color: #fff;
  border-top-right-radius: 6rpx;
}

.bubble-ai {
  background: #fff;
  border-top-left-radius: 6rpx;
  box-shadow: 0 2rpx 12rpx rgba(31, 35, 41, 0.04);

  &.is-thinking {
    color: var(--color-text-sub);
    font-size: 26rpx;
  }
}

.input-bar {
  display: flex;
  align-items: center;
  padding: 20rpx 24rpx;
  background: #fff;
  border-top: 2rpx solid var(--color-border);
}

.input-box {
  flex: 1;
  height: 80rpx;
  background: var(--color-bg);
  border-radius: 16rpx;
  padding: 0 24rpx;
  font-size: 28rpx;
  box-sizing: border-box;
}

.input-ph {
  color: var(--color-text-weak);
  font-size: 26rpx;
}

.send-btn {
  margin-left: 20rpx;
  padding: 0 36rpx;
  height: 80rpx;
  line-height: 80rpx;
  background: var(--color-primary);
  color: #fff;
  border-radius: 16rpx;
  font-size: 28rpx;

  &.is-disabled {
    opacity: 0.5;
  }
}
</style>
