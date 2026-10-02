/**
 * 学情诊断接口
 * 对应 DiagonsisController（注意后端拼写是 diagonsis，不是 diagnosis）
 */
import { get, post } from '../request'

export const diagnosisAPI = {
  /** 六维画像 */
  profile: (studentId) => get(`/api/diagonsis/profile/${studentId}`),

  /** 诊断历史 */
  history: (studentId) => get(`/api/diagonsis/history/${studentId}`),

  /** 【闭环第 2 步】引导式对话诊断：开始 */
  chatStart: (data) => post('/api/diagonsis/chat/start', data),

  /** 【闭环第 2 步】引导式对话诊断：作答 */
  chatAnswer: (data) => post('/api/diagonsis/chat/answer', data),

  /** 文档诊断 */
  uploadFile: (data) => post('/api/diagonsis/uploadfile', data),

  /** 试卷诊断 */
  exam: (data) => post('/api/diagonsis/exam', data),

  submit: (data) => post('/api/diagonsis/submit', data)
}

export default diagnosisAPI
