<template>
  <!-- 错题答疑页（原「AI陪练」降级入口）
       合规叙事：这是工具内的答疑功能，不是开放式 AI 对话产品 -->
  <view class="tutor-page">
    <view class="tutor-header">
      <view class="tutor-title">错题答疑</view>
      <view class="tutor-sub">
        老师不会直接给答案，会一步步引导你自己想通
      </view>
    </view>

    <scroll-view class="msg-list" scroll-y :scroll-into-view="scrollTo">
      <view v-if="messages.length === 0" class="empty-state">
        <view class="empty-title">把不会的题发过来</view>
        <view class="empty-desc">
          可以直接粘贴题目文字<br />
          或者描述你卡在哪一步
        </view>
      </view>

      <view
        v-for="(msg, i) in messages"
        :id="'msg' + i"
        :key="i"
        class="msg-row"
        :class="msg.role === 'user' ? 'is-user' : 'is-ai'"
      >
        <view class="bubble" :class="msg.role === 'user' ? 'bubble-user' : 'bubble-ai'">
          <text>{{ msg.content || msg.phase || "正在处理…" }}</text>
        </view>
      </view>

      <view v-if="sending" class="msg-row is-ai">
        <view class="bubble bubble-ai is-thinking">正在分析你的问题…</view>
      </view>

      <view id="msg-bottom" style="height: 20rpx"></view>
    </scroll-view>

    <view class="input-bar">
      <input
        v-model="draft"
        class="input-box"
        placeholder="描述你不会的题…"
        placeholder-class="input-ph"
        confirm-type="send"
        @confirm="onSend"
      />
      <view class="send-btn" :class="{ 'is-disabled': sending }" @tap="onSend">发送</view>
    </view>

    <view class="disclaimer-bar">
      解析内容由智能工具生成，仅供参考，请以教材为准
    </view>
  </view>
</template>

<script setup>
import { nextTick, ref } from 'vue'
import chatAPI from '@/api/modules/chat'
import { getStudentId, getToken, redirectToLogin } from '@/utils/auth'

const messages = ref([])
const draft = ref('')
const sending = ref(false)
const scrollTo = ref('')
const sessionId = ref('')

function onSend() {
  const text = draft.value.trim()
  if (!text || sending.value) return
  if (!getToken()) return redirectToLogin()

  messages.value.push({ role: 'user', content: text })
  draft.value = ''
  sending.value = true
  const aiMessage = { role: 'ai', content: '', phase: '正在分析你的问题…' }
  messages.value.push(aiMessage)
  scrollToBottom()

  chatAPI.sendStream({
    studentId: getStudentId(),
    sessionId: sessionId.value,
    content: text,
    intent: 'agent'
  }, {
    onPhase: (phase) => {
      aiMessage.phase = phase
      scrollToBottom()
    },
    onToken: (token) => {
      aiMessage.content += token
      aiMessage.phase = ''
      scrollToBottom()
    },
    onDone: (response) => {
      if (response && response.sessionId) sessionId.value = response.sessionId
      if (!aiMessage.content && response && response.content) aiMessage.content = response.content
      aiMessage.phase = ''
      sending.value = false
      scrollToBottom()
    },
    onError: () => {
      aiMessage.content = '网络不太顺畅，稍后再试一次吧。'
      aiMessage.phase = ''
      sending.value = false
      scrollToBottom()
    }
  })
}
function scrollToBottom() {
  nextTick(() => {
    scrollTo.value = 'msg-bottom'
  })
}
</script>

<style lang="scss" scoped>
.tutor-page {
  display: flex;
  flex-direction: column;
  height: 100vh;
  background: var(--color-bg);
}

.tutor-header {
  padding: 32rpx;
  background: #fff;
  border-bottom: 2rpx solid var(--color-border);

  .tutor-title {
    font-size: 34rpx;
    font-weight: 600;
    margin-bottom: 8rpx;
  }

  .tutor-sub {
    font-size: 24rpx;
    color: var(--color-text-sub);
    line-height: 1.5;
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

  &.is-user {
    justify-content: flex-end;
  }

  &.is-ai {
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
  color: var(--color-text);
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

.disclaimer-bar {
  padding: 12rpx 24rpx 20rpx;
  background: #fff;
  font-size: 20rpx;
  color: var(--color-text-weak);
  text-align: center;
}
</style>
