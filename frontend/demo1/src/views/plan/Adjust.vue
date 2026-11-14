<template>
  <div class="plan-adjust">
    <el-card shadow="hover">
      <template #header>
        <div class="header">
          <span class="page-title">调整学习计划</span>
          <el-button @click="$router.back()">
            <el-icon><ArrowLeft /></el-icon> 返回
          </el-button>
        </div>
      </template>

      <el-form :model="adjustForm" label-width="100px" style="max-width: 600px">
        <el-form-item label="调整方式">
          <el-radio-group v-model="adjustForm.mode">
            <el-radio value="AI">AI 智能调整</el-radio>
            <el-radio value="USER">手动调整</el-radio>
          </el-radio-group>
        </el-form-item>

        <el-form-item label="调整原因" required>
          <el-input
            v-model="adjustForm.reason"
            type="textarea"
            :rows="3"
            placeholder="请说明调整原因..."
          />
        </el-form-item>

        <template v-if="adjustForm.mode === 'AI'">
          <el-form-item label="用户反馈">
            <el-input
              v-model="adjustForm.feedback"
              type="textarea"
              :rows="3"
              placeholder="如：上周听力很差、作业太多完成不了..."
            />
          </el-form-item>
          <el-form-item label="困难点">
            <el-input v-model="adjustForm.difficulties" placeholder="如：虚拟语气、定语从句..." />
          </el-form-item>
          <el-form-item label="时间调整">
            <el-input
              v-model="adjustForm.timeAdjustment"
              placeholder="如：每天只有15分钟、增加到1小时..."
            />
          </el-form-item>
        </template>

        <template v-else>
          <el-form-item label="调整内容">
            <el-input
              v-model="adjustForm.adjustments"
              type="textarea"
              :rows="5"
              placeholder='请输入计划调整的JSON，例如 {"schedule":[{"time":"08:00","category":"vocab","moduleId":"v1","name":"词汇复习","duration":15}]}'
            />
          </el-form-item>
        </template>

        <el-form-item>
          <el-button type="primary" @click="handleAdjust" :loading="loading">提交调整</el-button>
          <el-button @click="$router.back()">取消</el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { planAPI } from '@/api/modules/plan'
import { ElMessage } from 'element-plus'
import { ArrowLeft } from '@element-plus/icons-vue'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const adjustForm = ref({
  mode: 'AI',
  reason: '',
  feedback: '',
  difficulties: '',
  timeAdjustment: '',
  adjustments: ''
})

const handleAdjust = async () => {
  if (loading.value) return
  if (!adjustForm.value.reason.trim()) {
    ElMessage.warning('请填写调整原因')
    return
  }
  loading.value = true
  try {
    if (adjustForm.value.mode === 'AI') {
      const { reason, feedback, difficulties, timeAdjustment } = adjustForm.value
      await planAPI.adjustPlanByAI(route.params.id, { reason, feedback, difficulties, timeAdjustment })
    } else {
      let changes
      try { changes = JSON.parse(adjustForm.value.adjustments) } catch { throw new Error('请输入有效的计划JSON对象') }
      if (!changes || typeof changes !== 'object' || Array.isArray(changes) || !Object.keys(changes).length) {
        throw new Error('调整内容不能为空')
      }
      await planAPI.adjustPlan(route.params.id, adjustForm.value)
    }
    ElMessage.success('调整成功')
    router.push(`/plan/detail/${route.params.id}`)
  } catch (error) {
    console.error('调整失败:', error)
    ElMessage.error(error.message || '调整失败，请稍后重试')
  } finally {
    loading.value = false
  }
}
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
</style>
