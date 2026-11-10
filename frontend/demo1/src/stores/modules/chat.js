// @ts-check
import { defineStore } from 'pinia'
import { ref } from 'vue'
import { chatAPI } from '@/api/modules/chat'

//组合式API
export const useChatStore = defineStore('chat', () => {
  // 定义state
  const sessions = ref(/** @type {import('@/types/learning').ChatSession[]} */ ([]))
  const currentSessionId = ref('')
  const messages = ref(/** @type {import('@/types/learning').ChatMessage[]} */ ([]))
  const loading = ref(false)

  //定义action
  //添加消息
  /** @param {Omit<import('@/types/learning').ChatMessage, 'id'> & { id?: string | number }} msg */
  const addMessage = (msg) => {
    const message = {
      id: Date.now() + Math.random(),
      ...msg
    }
    messages.value.push(message)
    return messages.value[messages.value.length - 1]
  }

  const updateMessage = (id, patch) => {
    const index = messages.value.findIndex((message) => message.id === id)
    if (index === -1) return null
    messages.value[index] = { ...messages.value[index], ...patch }
    messages.value = [...messages.value]
    return messages.value[index]
  }

  const removeMessage = (id) => {
    messages.value = messages.value.filter((message) => message.id !== id)
  }

  const sendMessage = async (data) => {
    loading.value = true
    try {
      let response
      if (data.files && data.files.length > 0) {
        const formData = new FormData()
        formData.append('studentId', data.studentId)
        formData.append('sessionId', currentSessionId.value)
        formData.append('description', data.content)
        data.files.forEach((file) => formData.append('file', file))
        // 使用聊天文件上传接口（不触发学情诊断）
        response = await chatAPI.uploadFile(formData)
      } else {
        response = await chatAPI.sendMessage({
          studentId: data.studentId,
          sessionId: currentSessionId.value,
          content: data.content
        })
      }
      return response
    } finally {
      loading.value = false
    }
  }

  // 流式对话已收敛到 composables/useChatStream.js（状态机 + 重试 + 停止 + 清理），
  // store 只负责消息与会话状态

  const loadSessions = async (studentId) => {
    try {
      const resp = await chatAPI.getSessions(studentId)
      sessions.value = resp || []
    } catch (err) {
      console.error('加载会话失败:', err)
      sessions.value = []
    }
  }

  const loadHistory = async (sessionId) => {
    currentSessionId.value = sessionId
    try {
      const resp = await chatAPI.getHistory(sessionId)
      messages.value = (resp || []).map((item) => {
        let metadata = {}
        try { metadata = item.metadata ? JSON.parse(item.metadata) : {} } catch { /* Legacy rows may have no metadata. */ }
        return { ...metadata, id: item.id, role: item.role, content: item.content, state: 'done' }
      })
    } catch (err) {
      console.error('加载历史记录失败:', err)
      messages.value = []
    }
  }

  const newSession = () => {
    currentSessionId.value = 'session-' + Date.now()
    messages.value = [
      {
        id: Date.now(),
        role: 'assistant',
        content:
          '您好！我是您的 AI 学伴。您可以问我任何英语学习相关的问题，也可以上传资料让我帮您分析。\n\n比如：\n·「帮我解释一下虚拟语气」\n·「这道阅读题为什么选 C」\n·「帮我看看这个文件里的语法错误」\n·「给我一些雅思口语 Part 2 的话题练习」'
      }
    ]
  }

  return {
    sessions,
    currentSessionId,
    messages,
    loading,
    addMessage,
    updateMessage,
    removeMessage,
    sendMessage,
    newSession,
    loadSessions,
    loadHistory
  }
})
