import request from '../request'

export const learningAPI = {
  generateVocabularyQuestions: data => request.post('/api/learning/vocabulary/generate-questions', data),
  submitFreeVocabulary: data => request.post('/api/learning/vocabulary/submit-free', data),
  getTodayTasks: () => request.get('/api/learning/tasks/today'),
  // 获取计划总览
  /** @returns {Promise<import('@/types/ability').AbilityPlanProgress | null>} */
  getActivePlanOverview: (studentId, config = {}) => request.get(`/api/learning/plan/${studentId}`, config),

  // 获取分区列表
  getPlanSections: (planId) => request.get(`/api/learning/plan/${planId}/sections`),

  // 获取分区任务
  getTasksBySection: (data) => request.get('/api/learning/section/tasks', { params: data }),

  // 获取任务详情
  getTaskDetail: (taskId) => request.get(`/api/learning/task/${taskId}`),

  // 已完成任务只读回看；未完成时返回 null。
  getTaskResult: (taskId) => request.get(`/api/learning/task/${taskId}/result`, { skipErrorMessage: true }),

  // 开始任务
  startTask: (data, config) => request.post('/api/learning/start', data, config),

  // 提交任务
  submitTask: (data) => request.post('/api/learning/submit', data),

  // 提交口语评测结果（Web Speech API 识别后提交）
  submitSpeech: (data) => request.post('/api/learning/speaking/submit', data),

  // 获取随机单词（无任务ID时直接训练用）
  getRandomWords: (category = 'CET4', count = 10) =>
    request.get('/api/learning/vocabulary/random', {
      params: { category, count }
    }),

  // SM-2 复习队列：到期复习词优先 + 新词补位
  getReviewQueue: (category = 'CET4', size = 20) =>
    request.get('/api/learning/vocabulary/review-queue', {
      params: { category, size }
    }),

  // 词训练结果回写：SM-2 调度 + 不认识的词进错题本
  submitReviewResult: (data) => request.post('/api/learning/vocabulary/review-result', data),

  // 获取学习记录
  /** @returns {Promise<import('@/types/ability').AbilityLearningRecord[]>} */
  getRecords: (studentId, limit, config = {}) =>
    request.get(`/api/learning/records/${studentId}`, {
      ...config,
      params: { limit }
    }),

  // -------------------- 听力材料相关接口 --------------------

  // 获取听力材料列表
  getListeningMaterials: (category = 'CET4') =>
    request.get('/api/learning/listening/materials', {
      params: { category }
    }),

  // 获取听力材料可选年份
  getListeningYears: () => request.get('/api/learning/listening/years'),

  // 获取听力材料详情
  getMaterialDetail: (id) => request.get(`/api/learning/listening/material/${id}`),

  // -------------------- AI 听力题目生成与评估 --------------------

  // AI 生成听力题目
  generateListeningQuestions: (data) =>
    request.post('/api/learning/listening/generate-questions', data),

  // 显式重练已完成的听力任务，重置完成状态并发放新一轮练习。
  restartListeningTask: (data) => request.post('/api/learning/listening/restart', data),

  // AI 评估听力答案
  evaluateListeningAnswers: (data) =>
    request.post('/api/learning/listening/evaluate-answers', data),

  // 自由模式听力提交（生成题目 + 评估 + 保存记录 + 积分）
  submitFreeListening: (data) => request.post('/api/learning/listening/submit-free', data),

  // AI 生成语法题目
  generateGrammarQuestions: (data) =>
    request.post('/api/learning/grammar/generate-questions', data),

  // 自由模式语法提交
  submitFreeGrammar: (data) => request.post('/api/learning/grammar/submit-free', data),

  // AI 生成阅读题目（自由模式）
  generateReadingQuestions: (data, config) =>
    request.post('/api/learning/reading/generate-questions', data, config),

  // 自由模式阅读提交
  submitFreeReading: (data) => request.post('/api/learning/reading/submit-free', data),

  // AI 生成翻译题目
  generateTranslationSource: (data) =>
    request.post('/api/learning/translation/generate-source', data),

  // -------------------- AI 口语评估 --------------------

  // AI 生成口语话题（结合学情 + 任务名称）
  getSpeakingTopic: (studentId, taskName) =>
    request.get('/api/learning/speaking/topic', {
      params: { studentId, taskName }
    }),

  // AI 评估口语
  evaluateSpeaking: (data) => request.post('/api/learning/speaking/evaluate', data),

  // -------------------- AI 写作题目生成 --------------------

  // AI 生成写作题目（结合学情 + 考试类型）
  generateWritingTopic: (studentId, taskName, previousDetail) =>
    request.get('/api/learning/writing/generate-topic', {
      params: { studentId, taskName, previousDetail }
    }),

  // -------------------- 学习统计 --------------------
  getStats: (studentId) => request.get(`/api/learning/stats/${studentId}`),

  // 身份由服务端从登录态获取，统计与正文使用同一范围。
  getReport: (period, signal) => request.get('/api/learning/report', {
    params: { period }, signal, skipErrorMessage: true
  }),
  analyzeReport: (period, signal) => request.post('/api/learning/report/analyze', null, {
    params: { period }, signal, skipErrorMessage: true
  })
}
