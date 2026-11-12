<template>
  <div id="app">
    <WordFlowBackground />
    <div class="app-content">
      <router-view v-slot="{ Component }">
        <component :is="Component" class="app-page-surface" />
      </router-view>
    </div>
    <!-- 全局登录/注册弹窗 -->
    <AuthDialog />
  </div>
</template>

<script setup>
import AuthDialog from '@/components/AuthDialog.vue'
import WordFlowBackground from '@/components/WordFlowBackground.vue'
</script>

<style>
#app {
  --content-gutter: 24px;
  --content-surface-bg: rgba(241, 243, 245, 0.75);
  position: relative;
  isolation: isolate;
  width: 100%;
  min-height: 100vh;
  /* 全站统一使用系统中文字体栈，确保中文、英文和数字字形一致 */
  font-family:
    'PingFang SC',
    'Hiragino Sans GB',
    'Microsoft YaHei',
    -apple-system,
    BlinkMacSystemFont,
    'Segoe UI',
    sans-serif;
}

.app-content {
  position: relative;
  z-index: 1;
  min-height: 100vh;
}

/* 仅路由页外层透出全站背景，覆盖页面自身的 scoped 底色。 */
.app-page-surface {
  background: transparent !important;
}

/* 主内容的灰色承载层，独立于流动背景和白色内容卡片。 */
.content-surface {
  position: relative;
  width: 100%;
  min-width: 0;
  background: var(--content-surface-bg);
  border: 1px solid rgba(214, 219, 225, 0.4);
  border-radius: 16px;
  box-shadow: 0 8px 28px rgba(22, 32, 45, 0.02);
}

@media (max-width: 768px) {
  #app {
    --content-gutter: 12px;
  }

  .content-surface {
    border-radius: 12px;
  }
}
</style>
