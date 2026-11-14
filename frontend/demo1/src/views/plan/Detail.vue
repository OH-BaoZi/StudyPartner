<template>
  <div class="plan-detail">
    <el-card shadow="hover">
      <template #header>
        <div class="header">
          <span class="page-title">计划详情</span>
          <el-button @click="$router.push('/plan/overview')">
            <el-icon><ArrowLeft /></el-icon> 返回
          </el-button>
        </div>
      </template>

      <el-skeleton v-if="loading" :rows="6" animated />
      <el-result v-else-if="error" icon="warning" :title="error">
        <template #extra><el-button @click="loadPlan">重新加载</el-button></template>
      </el-result>
      <el-empty v-else-if="!plan" description="学习计划不存在" />
      <div v-else class="detail-content">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="计划名称">{{ plan.planName }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="plan.isActive ? 'success' : 'info'">
              {{ plan.isActive ? '进行中' : '已停用' }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="长期目标">{{ plan.longTermGoal || planData.longTermGoal || '暂未设置' }}</el-descriptions-item>
          <el-descriptions-item label="开始日期">{{ plan.startDate }}</el-descriptions-item>
          <el-descriptions-item label="结束日期">{{ plan.endDate }}</el-descriptions-item>
          <el-descriptions-item label="当前进度">
            <el-progress :percentage="plan.progress || 0" />
          </el-descriptions-item>
        </el-descriptions>

        <div v-if="milestones.length" style="margin-top: 30px">
          <h4>里程碑</h4>
          <el-timeline>
            <el-timeline-item
              v-for="(ms, index) in milestones"
              :key="index"
              :timestamp="'第' + ms.week + '周'"
              placement="top"
            >
              <el-card shadow="hover">
                <h4>{{ ms.focus }}</h4>
                <p>{{ ms.target }}</p>
              </el-card>
            </el-timeline-item>
          </el-timeline>
        </div>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import { useRoute } from 'vue-router'
import { planAPI } from '@/api/modules/plan'
import { ArrowLeft } from '@element-plus/icons-vue'

const route = useRoute()
const plan = ref(null)
const loading = ref(false)
const error = ref('')
let loadSequence = 0
const planData = computed(() => {
  try { return JSON.parse(plan.value?.planJson || '{}') } catch { return {} }
})

const milestones = computed(() => {
  try {
    const value = plan.value?.milestones || planData.value.milestones || []
    const result = typeof value === 'string' ? JSON.parse(value) : value
    return Array.isArray(result) ? result : []
  } catch {
    return []
  }
})

const loadPlan = async () => {
  const sequence = ++loadSequence
  loading.value = true
  error.value = ''
  plan.value = null
  try {
    const data = await planAPI.getPlansDetail(route.params.id)
    if (sequence === loadSequence) plan.value = data
  } catch (cause) {
    if (sequence === loadSequence) error.value = cause?.response?.status === 404 ? '学习计划不存在或无法访问' : '加载计划失败，请重试'
  } finally {
    if (sequence === loadSequence) loading.value = false
  }
}
watch(() => route.params.id, loadPlan, { immediate: true })
</script>

<style scoped>
.header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.page-title {
  font-size: 18px;
  font-weight: 600;
}
.detail-content {
  padding: 10px 0;
}
</style>
