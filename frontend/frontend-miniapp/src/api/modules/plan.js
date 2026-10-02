/**
 * 学习计划接口
 * 对应 PlanController + LearningController 的计划部分
 */
import { get, post, put } from '../request'

export const planAPI = {
  /** 【闭环第 3 步】AI 生成学习计划 */
  generate: (data) => post('/api/plan/generate', data),

  /** 历史计划 */
  history: (studentId) => get(`/api/plan/history/${studentId}`),

  /** 【首页用】今日任务 */
  today: (studentId) => get(`/api/plan/today/${studentId}`),

  /** 计划详情 */
  detail: (planId) => get(`/api/plan/${planId}`),

  /** 更新进度 */
  updateProgress: (planId, data) => put(`/api/plan/progress/${planId}`, data),

  /** 手动调整计划 */
  adjust: (planId, data) => put(`/api/plan/adjust/${planId}`, data),

  /** 【创新点】AI 自动调整计划 —— 反思循环的可见结果 */
  adjustByAI: (planId, data) => put(`/api/plan/adjustByAI/${planId}`, data),

  /** 重新生成 */
  regenerate: (studentId, data) => post(`/api/plan/regenerate/${studentId}`, data),

  /** 提交作业由 AI 批改 */
  verifySubmission: (data) => post('/api/plan/verify-submission', data),

  /** 学习计划总览 */
  learningPlan: (studentId) => get(`/api/learning/plan/${studentId}`),

  /** 计划章节 */
  sections: (planId) => get(`/api/learning/plan/${planId}/sections`)
}

export default planAPI
