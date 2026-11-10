import request from '../request'

export const wrongQuestionsAPI = {
  guide: (id) => request.post(`/api/wrong-questions/${id}/guide`),
  // 错题列表（status: UNRESOLVED/RESOLVED，可空；knowledgeId 可空）
  list: (params) => request.get('/api/wrong-questions', { params }),

  // 未解决错题数
  unresolvedCount: () => request.get('/api/wrong-questions/unresolved-count'),

  // 今日到期复习汇总：{dueWords, dueWrongQuestions}
  dueSummary: () => request.get('/api/wrong-questions/due-summary'),

  // 某知识点下的未解决错题（图谱节点详情用）
  byKnowledge: (knowledgeId, limit = 10) =>
    request.get(`/api/wrong-questions/by-knowledge/${knowledgeId}`, {
      params: { limit }
    }),

  // 手动/拍照确认后录入
  add: (data) => request.post('/api/wrong-questions', data),

  // 标记已解决
  resolve: (id) => request.post(`/api/wrong-questions/${id}/resolve`),

  // 拍照识别（multipart，返回题目草稿不入库）
  recognize: (formData) =>
    request.post('/api/wrong-questions/recognize', formData, {
      headers: { 'Content-Type': 'multipart/form-data' }
    }),

  // 生成同类题（以错题为种子）
  similar: (id) => request.post(`/api/wrong-questions/${id}/similar`),

  practiceState: (id, practiceId) => request.get(`/api/wrong-questions/${id}/practice/${practiceId}`),

  // 重练提交（服务端判分 + 掌握度回写）
  repractice: (id, data) => request.post(`/api/wrong-questions/${id}/repractice`, data)
}
