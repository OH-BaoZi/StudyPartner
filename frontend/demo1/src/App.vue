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
  font-family:
    'LoveIsFree',
    'SmileySans',
    -apple-system,
    BlinkMacSystemFont,
    'Segoe UI',
    'PingFang SC',
    'Hiragino Sans GB',
    'Microsoft YaHei',
    sans-serif;
}
</style>
