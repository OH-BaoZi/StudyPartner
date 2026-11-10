<template>
<ChatMessage v-for="msg in messages" :key="msg.id" :msg="msg" :tts-supported="ttsSupported" :speaking-key="speakingKey"
  @speak="emit('speak', $event)" @retry="emit('retry', $event)" />
</template>

<script setup>
// @ts-check
import ChatMessage from './ChatMessage.vue'
defineProps({ messages: { type: /** @type {import('vue').PropType<import('@/types/learning').ChatMessage[]>} */ (Array), default: () => [] }, ttsSupported: Boolean, speakingKey: { type: [String, Number], default: null } })
const emit = defineEmits(['speak', 'retry'])
</script>
