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

      <div v-if="plan" class="detail-content">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="计划名称">{{ plan.planName }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="plan.isActive ? 'success' : 'info'">
              {{ plan.isActive ? '进行中' : '已停用' }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="长期目标">{{ plan.longTermGoal }}</el-descriptions-item>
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
      <el-skeleton v-else :rows="6" animated />
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { planAPI } from '@/api/modules/plan'
import { ArrowLeft } from '@element-plus/icons-vue'

const route = useRoute()
const plan = ref(null)

const milestones = computed(() => {
  if (!plan.value?.milestones) return []
  try {
    return JSON.parse(plan.value.milestones)
  } catch {
    return []
  }
})

onMounted(async () => {
  try {
    plan.value = await planAPI.getPlansDetail(route.params.id)
  } catch (error) {
    console.error('加载计划详情失败:', error)
  }
})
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
