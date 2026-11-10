import type { StudentProfile } from '@/types/learning'

/** 普通接口已由 request 拦截器解包，直接返回业务 data。 */
export const diagnosisAPI: {
  getProfile(studentId: string): Promise<StudentProfile | null>
  getHistory(studentId: string, limit?: number): Promise<StudentProfile[]>
  diagnoseByFile(data: FormData): Promise<unknown>
  getExam(data: unknown): Promise<unknown>
  submitTest(data: unknown): Promise<unknown>
  generateListening(data: unknown): Promise<unknown>
  generateSpeaking(data: unknown): Promise<unknown>
  evaluateSpeaking(data: unknown): Promise<unknown>
  startChatDiagnosis(studentId: string): Promise<unknown>
  answerChatDiagnosis(data: unknown): Promise<unknown>
}
