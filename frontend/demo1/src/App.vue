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
  /* 正文字体栈：LoveIsFree 只覆盖拉丁字符，中文走系统字体；
     SmileySans（2.6MB）不在全局栈，仅 .meeko-h1 标题按需加载 */
  font-family:
    'LoveIsFree',
    -apple-system,
    BlinkMacSystemFont,
    'Segoe UI',
    'PingFang SC',
    'Hiragino Sans GB',
    'Microsoft YaHei',
    sans-serif;
}
</style>
