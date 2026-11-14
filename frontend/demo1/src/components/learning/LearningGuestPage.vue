<template>
  <div class="learning-guest-page">
    <div class="page-wrap">
      <div class="page-head animate-fade-up">
        <span class="meeko-eyebrow">{{ eyebrow }}</span>
        <h1>{{ title }}</h1>
        <p>{{ description }}</p>
      </div>

      <div class="empty-state">
        <h3>{{ loginTitle }}</h3>
        <p>{{ loginDescription }}</p>
        <button type="button" class="meeko-btn" @click="openLogin">登录 / 注册 →</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { useAuth } from '@/composables/useAuth'

defineProps({
  eyebrow: { type: String, required: true },
  title: { type: String, required: true },
  description: { type: String, required: true },
  loginTitle: { type: String, required: true },
  loginDescription: { type: String, required: true }
})

const { openLogin } = useAuth()
</script>

<style scoped lang="scss">
.learning-guest-page {
  padding: 80px 24px;
  background: var(--bg-page);
  min-height: calc(100vh - 56px - 80px);
}

.page-wrap {
  max-width: 1000px;
  margin: 0 auto;
}

.page-head {
  margin-bottom: 56px;

  .meeko-eyebrow {
    display: block;
    margin-bottom: 12px;
  }

  h1 {
    font-size: var(--fs-h2);
    color: var(--text-1);
    margin-bottom: 12px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-h2);
    line-height: 1.1;
  }

  p {
    font-size: var(--fs-body);
    color: var(--text-3);
  }
}

.empty-state {
  text-align: center;
  padding: 80px 20px;

  h3 {
    font-size: var(--fs-h4);
    color: var(--text-1);
    margin: 0 0 12px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
  }

  p {
    color: var(--text-3);
    margin-bottom: 32px;
    font-size: var(--fs-body);
  }

  .meeko-btn:focus-visible {
    outline: 2px solid var(--text-1);
    outline-offset: 4px;
  }
}

@media (max-width: 768px) {
  .learning-guest-page {
    padding: 48px 16px;
  }

  .page-wrap {
    padding: 32px 8px;
  }

  .empty-state {
    padding: 48px 0;
  }
}
</style>
