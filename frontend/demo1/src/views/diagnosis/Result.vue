<template>
  <div class="result-page">
    <el-card shadow="hover">
      <template #header>
        <span class="page-title">诊断结果</span>
      </template>
      <el-result icon="success" title="学情诊断完成" sub-title="AI 已为您生成个性化学习画像">
        <template #extra>
          <el-button type="primary" @click="$router.push('/plan/overview')">查看学习计划</el-button>
          <el-button @click="$router.push('/diagnosis')">重新诊断</el-button>
        </template>
      </el-result>
    </el-card>
  </div>
</template>

<script setup></script>

<style scoped>
.result-page {
  max-width: 600px;
  margin: 0 auto;
}
.page-title {
  font-size: 18px;
  font-weight: 600;
}
</style>
