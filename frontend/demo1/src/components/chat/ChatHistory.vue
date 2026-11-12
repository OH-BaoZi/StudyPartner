<template>
  <aside
    id="chat-history"
    class="chat-sidebar"
    :class="{ 'sidebar-open': showSidebar }"
    aria-labelledby="chat-history-title"
    :aria-hidden="!showSidebar"
    :inert="!showSidebar"
    @keydown.esc.stop.prevent="emit('close')"
  >
    <div class="sidebar-content">
      <div class="sidebar-header">
        <h3 id="chat-history-title">会话历史</h3>
        <button
          ref="closeButton"
          class="sidebar-close"
          type="button"
          aria-label="收起会话历史"
          title="收起会话历史"
          @click="emit('close')"
        >
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" aria-hidden="true">
            <path d="m14 7-5 5 5 5" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
        </button>
        <button class="new-session-btn" type="button" @click="emit('new-session')">+ 新会话</button>
      </div>
      <div class="session-list">
        <button
          v-for="s in sessions"
          :key="s.sessionId"
          type="button"
          class="session-item"
          :class="{ active: s.sessionId === currentSessionId }"
          :aria-current="s.sessionId === currentSessionId ? 'true' : undefined"
          :title="s.title"
          @click="emit('select', s.sessionId)"
        >
          <span class="session-title">{{ s.title }}</span>
          <span class="session-time">{{ formatTime(s.updateTime) }}</span>
        </button>
        <p v-if="!sessions.length" class="session-empty">暂无历史会话，开始一次新对话吧</p>
      </div>
    </div>
  </aside>
</template>

<script setup>
// @ts-check
import { ref } from 'vue'
import { formatTime } from '@/utils/chatPresentation'
defineProps({sessions: { type: /** @type {import('vue').PropType<import('@/types/learning').ChatSession[]>} */ (Array), default: () => [] }, currentSessionId: { type: String, default: '' }, showSidebar: Boolean })
const emit = defineEmits(['new-session', 'select', 'close'])
const closeButton = ref(/** @type {HTMLButtonElement | null} */ (null))
defineExpose({ focus: () => closeButton.value?.focus({ preventScroll: true }) })
</script>
