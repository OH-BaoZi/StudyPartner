import type { LearningPlan, PlanTask } from '@/types/learning'
export interface GeneratePlanRequest {
  studentId?: string
  targetExam?: string
  targetScore?: number | null
  deadline?: string
  description?: string
  schedule?: (Omit<PlanTask, 'moduleId'> & { moduleId: string; time: string })[]
}
export const planAPI: {
  reflect(): Promise<{ message: string }>
  generate(data: GeneratePlanRequest): Promise<LearningPlan>
  getTodayPlan(studentId: string): Promise<LearningPlan | null>
  getHistoryPlans(studentId: string): Promise<LearningPlan[]>
  getPlansDetail(planId: number): Promise<LearningPlan>
  updateProgress(planId: number, progress: number): Promise<void>
  adjustPlan(planId: number, data: unknown): Promise<LearningPlan>
  adjustPlanByAI(planId: number, data: unknown): Promise<LearningPlan>
  regenerate(studentId: string, data: GeneratePlanRequest): Promise<LearningPlan>
  deletePlan(planId: number): Promise<void>
  verifySubmission(data: FormData): Promise<unknown>
}
