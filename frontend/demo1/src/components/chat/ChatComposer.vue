<template>
<!-- 已选文件预览 -->
<div v-if="files.length" class="selected-files">
  <div v-for="(file, idx) in files" :key="idx" class="file-chip removable">
    <span class="file-name">{{ file.name }}</span>
    <span class="file-size">{{ formatSize(file.size) }}</span>
    <span class="remove-btn" @click="emit('remove-file', idx)">×</span>
  </div>
</div>

<!-- 输入区 - 去圆角 -->
<div class="chat-input">
  <input
    ref="fileInputRef"
    type="file"
    multiple
    accept=".pdf,.doc,.docx,.txt,.jpg,.png,.xlsx,.xls"
    style="display: none"
    @change="onFileSelected"
  />
  <a class="upload-btn" @click="fileInputRef?.click()" title="上传文件">+ 文件</a>
  <!-- 语音输入：按一次说一句，识别结果填入输入框（Chromium 系浏览器支持） -->
  <a
    v-if="sttSupported"
    class="mic-btn"
    :class="{ active: listening }"
    :title="listening ? '停止语音输入' : '语音输入'"
    @click="emit('listen')"
  >
    🎤
  </a>
  <input
    class="text-input"
    :value="modelValue" @input="emit('update:modelValue', eventValue($event))"
    placeholder="输入消息,或拖拽文件到聊天区上传..."
    :disabled="loading || streaming"
    @keyup.enter="emit('send')"
  />
  <!-- 流式进行中：发送按钮切换为停止按钮，中断生成 -->
  <a v-if="streaming" class="send-btn stop-btn" @click="emit('stop')"> ■ 停止 </a>
  <a
    v-else
    class="send-btn"
    @click="emit('send')"
    :class="{ disabled: loading || (!modelValue.trim() && !files.length) }"
  >
    {{ loading ? '发送中...' : '发送 →' }}
  </a>
</div>
<div class="speech-capability" :class="{ unavailable: !sttSupported }">
  <span v-if="sttSupported">语音输入与朗读由当前浏览器的 Web Speech 能力提供</span>
  <span v-else>当前浏览器不支持语音输入，请直接使用文字输入</span>
</div>
</template>

<script setup>
// @ts-check
import { ref } from 'vue'
import { formatSize } from '@/utils/chatPresentation'
defineProps({
  modelValue: { type: String, default: '' },
  files: { type: /** @type {import('vue').PropType<File[]>} */ (Array), default: () => [] },
  loading: Boolean, streaming: Boolean, sttSupported: Boolean, listening: Boolean
})
const emit = defineEmits(['update:modelValue', 'send', 'stop', 'listen', 'remove-file', 'files'])
const eventValue = (event) => /** @type {HTMLInputElement} */ (event.target).value
const fileInputRef = ref(/** @type {HTMLInputElement | null} */ (null))
const onFileSelected = (event) => {
  emit('files', Array.from(event.target.files || []))
  event.target.value = ''
}
</script>
