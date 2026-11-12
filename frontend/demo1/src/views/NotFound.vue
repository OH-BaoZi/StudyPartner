<template>
  <div class="not-found">
    <el-result class="content-surface not-found-surface" icon="warning" title="404" sub-title="抱歉，您访问的页面不存在">
      <template #extra>
        <el-button type="primary" @click="goHome">返回首页</el-button>
      </template>
    </el-result>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'

const router = useRouter()

const goHome = () => {
  router.push('/')
}
</script>

<style scoped>
.not-found {
  min-height: 100vh;
  padding: var(--content-gutter);
  display: flex;
  justify-content: center;
  align-items: center;
}

.not-found-surface {
  max-width: 560px;
}
</style>
