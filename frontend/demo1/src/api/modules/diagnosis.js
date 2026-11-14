import request from '../request'

export const diagnosisAPI = {
  // 上传学习资料诊断
  diagnoseByFile: (data) => request.post('/api/diagonsis/uploadfile', data),

  // 获取试卷测试题
  getExam: (data) => request.post('/api/diagonsis/exam', data),

  // 提交测试结果
  submitTest: (data) => request.post('/api/diagonsis/submit', data),

  // 获取学生当前学情
  getProfile: (studentId, config = {}) => request.get(`/api/diagonsis/profile/${studentId}`, config),

  // 获取学情诊断历史
  getHistory: (studentId, limit = 20, config = {}) =>
    request.get(`/api/diagonsis/history/${studentId}`, {
      ...config,
      params: { limit }
    }),

  // 生成听力诊断题目
  generateListening: (data) => request.post('/api/diagonsis/listening/generate', data),

  // 生成口语诊断题目
  generateSpeaking: (data) => request.post('/api/diagonsis/speaking/generate', data),

  // 评估口语结果
  evaluateSpeaking: (data) => request.post('/api/diagonsis/speaking/evaluate', data),

  // 对话式诊断：开始诊断（AI 先发问）
  startChatDiagnosis: (studentId) => request.post('/api/diagonsis/chat/start', { studentId }),

  // 对话式诊断：回答 AI 的问题并推进
  answerChatDiagnosis: (data) => request.post('/api/diagonsis/chat/answer', data)
}
