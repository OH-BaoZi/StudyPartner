<template>
  <section class="listening-review" aria-label="听力错题回顾">
    <div class="review-head">
      <div>
        <strong>听力回顾</strong>
        <span v-if="title" class="material-title">{{ title }}</span>
      </div>
      <button type="button" class="meeko-btn meeko-btn-ghost" :disabled="!audioUrl" @click="replay">
        重新听一次
      </button>
    </div>
    <p v-if="!transcriptText" class="review-hint">{{ audioUrl ? '暂无听力原文，可以重新听一次，再回看题目和解析。' : '暂无听力原文。' }}</p>
    <audio
      v-if="audioUrl"
      ref="audioRef"
      :src="audioUrl"
      controls
      preload="none"
      aria-label="原听力音频"
      @play="onPlay"
      @error="playbackError = '音频加载失败，请检查网络后点击“重新听一次”重试。'"
    ></audio>
    <p v-else class="review-hint">原听力音频未关联或已不可用，暂时无法重听。</p>
    <p v-if="playbackError" class="playback-error" role="alert">{{ playbackError }}</p>
    <router-link v-if="!audioUrl" to="/learning/listening" class="meeko-link">去听力训练</router-link>
    <details v-if="transcriptText" class="transcript">
      <summary>查看听力原文</summary>
      <p>{{ transcriptText }}</p>
    </details>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'

const props = defineProps({
  title: { type: String, default: '' },
  audioUrl: { type: String, default: '' },
  transcript: { type: String, default: '' },
  active: { type: Boolean, default: false }
})
const emit = defineEmits(['play'])
const audioRef = ref(null)
const playbackError = ref('')
const transcriptText = computed(() => props.transcript?.trim() || '')

const pause = () => {
  if (audioRef.value && !audioRef.value.paused) audioRef.value.pause()
}

const replay = async () => {
  const audio = audioRef.value
  if (!audio) return
  playbackError.value = ''
  try {
    if (audio.error) audio.load()
    audio.currentTime = 0
    await audio.play()
  } catch {
    playbackError.value = '暂时无法播放，请使用播放器的播放按钮，或检查网络后重试。'
  }
}

const onPlay = () => {
  playbackError.value = ''
  emit('play')
}

watch(() => props.active, active => {
  if (!active) pause()
})
watch(() => props.audioUrl, () => {
  pause()
  playbackError.value = ''
})
onBeforeUnmount(pause)
</script>

<style scoped lang="scss">
.listening-review {
  margin-top: 14px;
  padding: 14px;
  border: 1px solid var(--border-light);
  border-radius: 6px;
  background: var(--bg-soft);

  audio {
    display: block;
    width: 100%;
    min-width: 0;
    margin-top: 10px;
  }
}

.review-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  font-size: 13px;
}

.material-title {
  display: block;
  margin-top: 4px;
  color: var(--text-2);
  overflow-wrap: anywhere;
}

.review-hint,
.playback-error,
.transcript {
  margin: 10px 0 0;
  font-size: 13px;
  line-height: 1.7;
  color: var(--text-2);
}

.playback-error {
  color: #c53537;
}

.transcript {
  summary {
    cursor: pointer;
  }

  p {
    white-space: pre-wrap;
    overflow-wrap: anywhere;
  }
}
</style>
