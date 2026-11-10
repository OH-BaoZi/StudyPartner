import request from '../request'

export const planAPI = {
  reflect: () => request.post('/api/plan/reflect'),
  // 生成学习计划
  generate: (data) => request.post('/api/plan/generate', data),

  // 获取历史计划列表
  getHistoryPlans: (studentId) => request.get(`/api/plan/history/${studentId}`),

  // 获取今日学习计划
  getTodayPlan: (studentId) => request.get(`/api/plan/today/${studentId}`),

  // 获取计划详情
  getPlansDetail: (planId) => request.get(`/api/plan/${planId}`),

  // 更新计划进度
  updateProgress: (planId, progress) => request.put(`/api/plan/progress/${planId}`, { progress }),

  // 手动调整计划
  adjustPlan: (planId, data) => request.put(`/api/plan/adjust/${planId}`, data),

  // AI智能调整计划
  adjustPlanByAI: (planId, data) => request.put(`/api/plan/adjustByAI/${planId}`, data),

  // 重新生成计划
  regenerate: (studentId, data) => request.post(`/api/plan/regenerate/${studentId}`, data),

  // 删除计划
  deletePlan: (planId) => request.delete(`/api/plan/${planId}`),

  // AI 识别作业提交
  verifySubmission: (formData) =>
    request.post('/api/plan/verify-submission', formData, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
}
