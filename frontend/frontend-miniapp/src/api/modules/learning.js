/**
 * 学习任务接口（练习闭环）
 * 对应 LearningController
 */
import { get, post } from '../request'

export const learningAPI = {
  /** 【闭环第 4 步】开始任务（出题） */
  start: (data) => post('/api/learning/start', data),

  /** 【闭环第 5 步】提交作答（AI 评分 + 反馈） */
  submit: (data) => post('/api/learning/submit', data),

  /** 章节任务列表 */
  sectionTasks: (params) => get('/api/learning/section/tasks', params),

  /** 任务详情 */
  taskDetail: (taskId) => get(`/api/learning/task/${taskId}`),

  /** 学习记录 */
  records: (studentId) => get(`/api/learning/records/${studentId}`),

  /** 学习统计（用于"本周听力进步了 X 分"这类成长感文案） */
  stats: (studentId) => get(`/api/learning/stats/${studentId}`),

  // ---------- 单词 ----------
  randomVocabulary: (params) => get('/api/learning/vocabulary/random', params),

  // ---------- 听力 ----------
  listeningMaterials: (params) => get('/api/learning/listening/materials', params),
  listeningYears: () => get('/api/learning/listening/years'),
  listeningMaterial: (id) => get(`/api/learning/listening/material/${id}`),
  listeningGenerateQuestions: (data) => post('/api/learning/listening/generate-questions', data),
  listeningEvaluate: (data) => post('/api/learning/listening/evaluate-answers', data),
  listeningSubmitFree: (data) => post('/api/learning/listening/submit-free', data),

  // ---------- 阅读 / 语法 ----------
  readingGenerateQuestions: (data) => post('/api/learning/reading/generate-questions', data),
  readingSubmitFree: (data) => post('/api/learning/reading/submit-free', data),
  grammarGenerateQuestions: (data) => post('/api/learning/grammar/generate-questions', data),
  grammarSubmitFree: (data) => post('/api/learning/grammar/submit-free', data)
}

export default learningAPI
