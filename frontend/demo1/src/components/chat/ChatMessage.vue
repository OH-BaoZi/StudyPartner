<template>
<div class="message" :class="msg.role">
  <div class="msg-role">{{ msg.role === 'user' ? '我' : 'AI' }}</div>
  <div class="msg-content">
    <div v-if="msg.phase" class="agent-live-hint">
      <span class="agent-live-dot"></span>
      <span>{{ msg.phase }}</span>
    </div>
    <div
      v-if="msg.role === 'user' || msg.content"
      class="msg-bubble"
      :class="{ 'answer-body': msg.role === 'assistant', streaming: msg.state === 'streaming' }"
    >
      <!-- 用户消息保持纯文本渲染，避免把输入当 HTML 执行 -->
      <template v-if="msg.role === 'user'">{{ msg.content }}</template>
      <div v-else class="markdown-body" v-html="renderAssistantContent(msg)"></div>
    </div>

    <!-- 语音朗读：生成结束后可一键收听（Web Speech，浏览器本能力，无需后端） -->
    <div
      v-if="msg.role === 'assistant' && ttsSupported && !['pending', 'streaming'].includes(msg.state || '')"
      class="msg-actions"
    >
      <a class="voice-btn" @click="emit('speak', msg)">
        {{ speakingKey === msg.id ? '⏹ 停止朗读' : '🔊 朗读回答' }}
      </a>
    </div>

    <!-- 生成被用户主动停止：保留部分内容 -->
    <div v-if="msg.state === 'stopped'" class="msg-stopped">
      已停止生成，可继续提问或重新发送
    </div>

    <!-- 失败终态：分级错误文案 + 手动重试 -->
    <div v-if="msg.state === 'error'" class="msg-error">
      <span class="error-text">{{
        msg.errorInfo?.message || '抱歉，我遇到了一些问题，请稍后再试。'
      }}</span>
      <a v-if="msg.retryContent" class="retry-btn" @click="emit('retry', msg)">重试</a>
    </div>

    <!-- 掌握度变化卡片：批改回写的直接证据，"越用越懂你"看得见 -->
    <div v-if="msg.masteryDelta && msg.masteryDelta.length" class="mastery-delta">
      <div class="mastery-delta-title">
        <span>📈</span>
        <span>掌握度已更新</span>
      </div>
      <div
        v-for="d in msg.masteryDelta"
        :key="d.knowledgeId"
        class="mastery-delta-item"
      >
        <span class="delta-name">{{ d.knowledgeName || d.knowledgeId }}</span>
        <span class="delta-values">
          <template v-if="d.before != null">{{ d.before }}% → {{ d.after }}%</template>
          <template v-else>首次记录 {{ d.after }}%</template>
        </span>
        <span class="delta-trend" :class="deltaTrend(d)">{{ deltaTrendText(d) }}</span>
      </div>
    </div>

    <!-- 正文完整展开，辅助依据放在回答之后按需查看。 -->
    <details
      v-if="msg.role === 'assistant' && (msg.memoryInjected || msg.agentTrace?.length || msg.timings)"
      class="answer-details"
    >
      <summary>
        学习依据与过程
        <span v-if="msg.agentTrace?.length" class="answer-details-count">{{ msg.agentTrace.length }} 项学习操作</span>
      </summary>
      <div class="answer-details-content">
        <div v-if="msg.memoryInjected" class="memory-hint">
          {{ msg.contextSummary || '已结合你的学情画像作答' }}
        </div>
        <ChatToolTrace :steps="msg.agentTrace" />
        <details v-if="msg.timings" class="answer-timings">
          <summary>本次响应耗时{{ msg.replayed ? '（已恢复结果）' : '' }}</summary>
          <p>模型 {{ msg.timings.modelCalls }} 次 · 工具 {{ msg.timings.toolMs }}ms ·
            首个正文 {{ msg.timings.firstVisibleTokenMs >= 0 ? msg.timings.firstVisibleTokenMs + 'ms' : '未发送正文' }} · 完成 {{ msg.timings.totalMs }}ms</p>
        </details>
      </div>
    </details>
    <!-- RAG 引用来源：回答依据了资料库里的哪些材料，可追溯 -->
    <ChatCitations :citations="msg.citations" :content="msg.content" />
    <div v-if="msg.files && msg.files.length" class="msg-files">
      <div v-for="(file, idx) in msg.files" :key="idx" class="file-chip">
        <span class="file-name">{{ file.name }}</span>
        <span class="file-size">{{ formatSize(file.size) }}</span>
      </div>
    </div>
  </div>
</div>
</template>

<script setup>
// @ts-check
import ChatToolTrace from './ChatToolTrace.vue'
import ChatCitations from './ChatCitations.vue'
import { renderMarkdown, linkCitations } from '@/utils/markdown'
import { deltaTrend, deltaTrendText, formatSize } from '@/utils/chatPresentation'
defineProps({ msg: { type: /** @type {import('vue').PropType<import('@/types/learning').ChatMessage>} */ (Object), required: true }, ttsSupported: Boolean, speakingKey: { type: [String, Number], default: null } })
const emit = defineEmits(['speak', 'retry'])
const renderAssistantContent = (msg) => renderMarkdown(linkCitations(msg.content, msg.citations))
</script>
