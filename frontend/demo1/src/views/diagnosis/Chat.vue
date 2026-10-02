<template>
  <div class="chat-page">
    <el-card shadow="never" class="chat-card">
      <template #header>
        <div class="chat-header">
          <span class="page-title">AI 学伴对话</span>
          <el-button text @click="$router.push('/diagnosis')">
            <el-icon><ArrowLeft /></el-icon> 返回
          </el-button>
        </div>
      </template>

      <div class="chat-messages" ref="messageContainer">
        <div
          v-for="msg in messages"
          :key="msg.id"
          class="message"
          :class="msg.role"
        >
          <el-avatar :size="36" class="msg-avatar">
            {{ msg.role === 'user' ? '我' : 'AI' }}
          </el-avatar>
          <div class="msg-bubble">{{ msg.content }}</div>
        </div>
        <div v-if="loading" class="message assistant">
          <el-avatar :size="36" class="msg-avatar">AI</el-avatar>
          <div class="msg-bubble typing">AI 正在思考...</div>
        </div>
      </div>

      <div class="chat-input">
        <el-input
          v-model="userInput"
          placeholder="请输入您的回答..."
          :disabled="loading"
          @keyup.enter="sendMessage"
        >
          <template #append>
            <el-button type="primary" @click="sendMessage" :loading="loading">
              发送
            </el-button>
          </template>
        </el-input>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, nextTick, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useStudentStore } from '@/stores/modules/student'
import { chatAPI } from '@/api/modules/chat'
import { ArrowLeft } from '@element-plus/icons-vue'

const router = useRouter()
const userStore = useStudentStore()

const userInput = ref('')
const loading = ref(false)
const sessionId = ref('')
const messageContainer = ref(null)

const messages = ref([
  {
    id: 1,
    role: 'assistant',
    content: '您好！我是您的智能学伴。首先，请告诉我您的学习目标是什么？（例如：通过四级考试、通过六级考试、提高口语能力等）'
  }
])

onMounted(() => {
  sessionId.value = 'session-' + Date.now()
})

const scrollToBottom = () => {
  nextTick(() => {
    if (messageContainer.value) {
      messageContainer.value.scrollTop = messageContainer.value.scrollHeight
    }
  })
}

const sendMessage = async () => {
  const content = userInput.value.trim()
  if (!content || loading.value) return

  // 添加用户消息
  messages.value.push({
    id: Date.now(),
    role: 'user',
    content
  })
  userInput.value = ''
  scrollToBottom()

  loading.value = true
  try {
    const response = await chatAPI.sendMessage({
      studentId: userStore.getUserId,
      sessionId: sessionId.value,
      content
    })

    messages.value.push({
      id: Date.now(),
      role: 'assistant',
      content: response?.content || '收到您的信息，正在分析中...'
    })

    // 如果有画像更新，提示用户
    if (response?.profileUpdate) {
      messages.value.push({
        id: Date.now() + 1,
        role: 'assistant',
        content: '您的学情画像已更新！'
      })
    }
  } catch (error) {
    messages.value.push({
      id: Date.now(),
      role: 'assistant',
      content: '抱歉，我遇到了一些问题，请稍后再试。'
    })
  } finally {
    loading.value = false
    scrollToBottom()
  }
}
</script>

<style scoped lang="scss">
.chat-page {
  height: calc(100vh - 100px);
}

.chat-card {
  height: 100%;
  display: flex;
  flex-direction: column;

  :deep(.el-card__body) {
    flex: 1;
    display: flex;
    flex-direction: column;
    padding: 0;
    overflow: hidden;
  }
}

.chat-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.page-title {
  font-size: 16px;
  font-weight: 600;
}

.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 20px;
}

.message {
  display: flex;
  gap: 12px;
  margin-bottom: 20px;

  &.user {
    flex-direction: row-reverse;

    .msg-bubble {
      background: #409eff;
      color: white;
    }
  }

  &.assistant {
    .msg-bubble {
      background: #f5f7fa;
      color: #303133;
    }
  }
}

.msg-avatar {
  flex-shrink: 0;
  background: #667eea;
  color: white;
  font-size: 14px;
}

.msg-bubble {
  max-width: 70%;
  padding: 12px 16px;
  border-radius: 12px;
  line-height: 1.6;
  font-size: 14px;
  word-break: break-word;

  &.typing {
    color: #909399;
    font-style: italic;
  }
}

.chat-input {
  padding: 16px 20px;
  border-top: 1px solid #ebeef5;
}
</style>