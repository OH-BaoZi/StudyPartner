<template>
  <div id="app">
    <router-view />
    <!-- 全局登录/注册弹窗 -->
    <AuthDialog />
  </div>
</template>

<script setup>
import AuthDialog from '@/components/AuthDialog.vue'
</script>

<style>
#app {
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
</style>
