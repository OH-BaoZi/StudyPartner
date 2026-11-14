export type LoadState = 'idle' | 'loading' | 'ready' | 'error'
export interface ApiError extends Error {
  code?: string
  status?: number
  info?: unknown
}
export interface Citation {
  index: number
  id?: number
  title?: string
  materialType?: string
  topic?: string
  difficulty?: number
  source?: string
  sourceUrl?: string
  snippet?: string
}
export interface RetrievalDetail {
  query?: string
  mode?: string
  found?: number
  degradationReason?: string
  citations?: Citation[]
}
export interface ToolTrace {
  tool: string
  costMs: number
  success: boolean
  label?: string
  detail?: RetrievalDetail
}
export interface MasteryDelta {
  knowledgeId: string
  knowledgeName?: string
  before?: number | null
  after: number
}
export interface Timings {
  modelCalls: number
  modelCallMs: number[]
  toolMs: number
  firstVisibleTokenMs: number
  totalMs: number
}
export interface ChatResponse {
  content: string
  sessionId: string
  requestId?: string
  replayed?: boolean
  agentTrace?: ToolTrace[]
  citations?: Citation[]
  agentUsed?: boolean
  memoryInjected?: boolean
  contextSummary?: string
  masteryDelta?: MasteryDelta[]
  timings?: Timings
}
export interface ChatMessage extends Partial<ChatResponse> {
  id: number | string
  role: 'user' | 'assistant' | 'system'
  content: string
  state?: 'pending' | 'streaming' | 'done' | 'stopped' | 'error'
  phase?: string
  errorInfo?: { code?: string; message?: string }
  retryContent?: string
  files?: { name: string; size: number }[]
}
export interface ChatSession { sessionId: string; title: string; updateTime?: string }
export interface ChatHistory { id: number; role: ChatMessage['role']; content: string; metadata?: string }
export interface StudentProfile {
  id: number
  studentId: string
  examType?: string
  targetScore?: number | null
  deadline?: string | null
  diagnosedAt?: string | null
  weaknesses?: string | null
  strengths?: string | null
  vocabularyScore?: number | null
  grammarScore?: number | null
  readingScore?: number | null
  listeningScore?: number | null
  writingScore?: number | null
  speakingScore?: number | null
  updatedAt?: string
}
export interface EvidenceFact {
  type: string
  description: string
  category?: string
  recordId?: number
  profileId?: number
  knowledgeId?: string
  recordedAt?: string
  value?: number
}
export interface RecommendationEvidence {
  status: string
  summary: string
  facts: EvidenceFact[]
  capturedAt?: string
  source?: 'MANUAL' | 'AI'
  previousPlanId?: number
  retainedTasks?: string[]
  addedTasks?: string[]
  removedTasks?: string[]
  changeReason?: string
  practiceId?: string
}
export interface PlanTask {
  taskId?: number
  taskType?: string
  status?: string
  moduleId: string
  category: string
  name: string
  duration: number
  difficulty?: string | number
  recommendationEvidence?: RecommendationEvidence
}
export interface TimeSlot { id: string; label: string; items: PlanTask[] }
export interface LearningPlan { id: number; studentId?: string; planName: string; planJson: string; progress: number; startDate?: string; endDate?: string; updatedAt?: string }
export interface DashboardTask extends PlanTask { key: string; time: string }
export interface KnowledgeMastery {
  knowledgeId: string
  masteryLevel: number | null
  attemptCount: number | null
  correctCount: number | null
}
export interface WeakPoint {
  knowledgeId: string
  name: string
  masteryLevel: number
  attemptCount: number
  correctCount: number | null
  isPreliminary: boolean
}
export interface DueSummary { dueWords: number; dueWrongQuestions: number }
export interface RecentProgress { value: string; label: string }
