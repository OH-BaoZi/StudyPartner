<template>
  <div class="task-generating" :class="{ compact }" role="status" aria-live="polite" aria-atomic="true">
    <span class="generation-spinner" aria-hidden="true"></span>
    <p class="generation-title">{{ title }}</p>
    <p class="generation-hint">
      <span class="generation-text">正在生成中，请等待</span>
      <span class="generation-dots" aria-hidden="true">
        <span>.</span><span>.</span><span>.</span>
      </span>
    </p>
  </div>
</template>

<script setup>
defineProps({
  title: { type: String, default: 'AI 正在生成学习任务' },
  compact: Boolean
})
</script>

<style scoped>
.task-generating {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 48px 16px;
  text-align: center;
}

.task-generating.compact {
  padding: 28px 8px;
}

.generation-spinner {
  width: 24px;
  height: 24px;
  box-sizing: border-box;
  border: 2px solid var(--border-light);
  border-top-color: var(--primary);
  border-radius: 50%;
  animation: generation-spin 0.8s linear infinite;
}

.generation-title {
  margin: 0;
  color: var(--text-1);
  font-size: 15px;
  line-height: 1.6;
}

.generation-hint {
  display: flex;
  align-items: baseline;
  justify-content: center;
  margin: 0;
  color: var(--text-3);
  font-size: 13px;
  line-height: 1.6;
}

.generation-text {
  animation: generation-reveal 3.2s steps(9, end) infinite;
}

.generation-dots {
  display: inline-flex;
  width: 1.2em;
  margin-left: 2px;
}

.generation-dots span {
  animation: generation-dot 1.4s ease-in-out infinite;
}

.generation-dots span:nth-child(2) {
  animation-delay: 0.2s;
}

.generation-dots span:nth-child(3) {
  animation-delay: 0.4s;
}

@keyframes generation-spin {
  to { transform: rotate(360deg); }
}

@keyframes generation-reveal {
  0% { clip-path: inset(0 100% 0 0); }
  45%, 100% { clip-path: inset(0); }
}

@keyframes generation-dot {
  0%, 80%, 100% { opacity: 0.25; }
  40% { opacity: 1; }
}

@media (prefers-reduced-motion: reduce) {
  .generation-spinner,
  .generation-text,
  .generation-dots span {
    animation: none;
  }
}
</style>
