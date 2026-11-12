<template>
  <span class="avatar-image" role="img" :aria-label="`${name}的头像`">
    <img
      v-if="imageUrl && !failed"
      :key="imageUrl"
      :src="imageUrl"
      alt=""
      @load="emit('load', imageUrl)"
      @error="handleError"
    />
    <span v-else aria-hidden="true">{{ name.trim().charAt(0) || 'U' }}</span>
  </span>
</template>

<script setup>
import { computed, ref, watch } from 'vue'

const props = defineProps({
  src: { type: String, default: '' },
  name: { type: String, default: '用户' }
})
const emit = defineEmits(['load', 'error'])
const failed = ref(false)
const imageUrl = computed(() => {
  if (!props.src) return ''
  // 与普通 API 请求使用同一个后端地址，兼容独立部署的前端。
  if (props.src.startsWith('/api/')) {
    const base = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '')
    return `${base}${props.src}`
  }
  return props.src
})
watch(imageUrl, () => { failed.value = false })
const handleError = () => {
  failed.value = true
  emit('error', imageUrl.value)
}
</script>

<style scoped lang="scss">
.avatar-image {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  overflow: hidden;
  background: var(--text-1);
  color: #fff;
  border-radius: var(--radius-sm);
  font-weight: var(--fw-heavy);

  img {
    display: block;
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}
</style>
