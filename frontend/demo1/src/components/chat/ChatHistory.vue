<template>
<div class="chat-sidebar" :class="{ 'sidebar-open': showSidebar }">
  <div class="sidebar-header">
    <h3>会话历史</h3>
    <a class="new-session-btn" @click="emit('new-session')">+ 新会话</a>
  </div>
  <div class="session-list">
    <div
      v-for="s in sessions"
      :key="s.sessionId"
      class="session-item"
      :class="{ active: s.sessionId === currentSessionId }"
      @click="emit('select', s.sessionId)"
    >
      <span class="session-title">{{ s.title }}</span>
      <span class="session-time">{{ formatTime(s.updateTime) }}</span>
    </div>
  </div>
</div>
</template>

<script setup>
// @ts-check
import { formatTime } from '@/utils/chatPresentation'
defineProps({sessions: { type: /** @type {import('vue').PropType<import('@/types/learning').ChatSession[]>} */ (Array), default: () => [] }, currentSessionId: { type: String, default: '' }, showSidebar: Boolean })
const emit = defineEmits(['new-session', 'select'])
</script>
