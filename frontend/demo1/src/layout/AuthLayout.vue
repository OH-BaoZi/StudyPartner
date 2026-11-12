<template>
  <div class="auth-layout">
    <div class="content-surface auth-content-surface">
      <router-view v-slot="{ Component }">
        <component :is="Component" class="app-page-surface" />
      </router-view>
    </div>
  </div>
</template>

<script setup></script>

<style scoped>
.auth-layout {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  min-height: 100vh;
  padding: var(--content-gutter);
}

.auth-content-surface {
  max-width: 560px;
}

.auth-content-surface > :deep(.app-page-surface) {
  min-height: auto;
}
</style>
