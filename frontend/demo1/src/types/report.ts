export type ReportPeriod = 'DAY' | 'WEEK' | 'ALL'

export interface ReportEvidence {
  recordId: number
  taskType: string
  label: string
  recordedAt: string
  score: number | null
  correctCount: number | null
  totalCount: number | null
  weakPoints: string[]
  feedback: string
}

export interface LearningReport {
  period: ReportPeriod
  title: string
  startDate: string
  endDate: string
  generatedAt: string
  mode: 'DATA' | 'AI'
  notice: string
  summary: string
  statistics: {
    recordCount: number
    scoredCount: number
    averageScore: number | null
    durationMinutes: number
    studyDays: number
    correctCount: number
    totalCount: number
    accuracyRate: number | null
    types: { taskType: string; label: string; count: number; averageScore: number | null }[]
  }
  sections: { key: string; title: string; content: string; evidenceIds: number[] }[]
  evidence: ReportEvidence[]
  activity: { date: string; count: number }[]
  diagnosisHistory: {
    id: number
    source: string
    diagnosedAt: string
    vocabularyScore: number | null
    grammarScore: number | null
    readingScore: number | null
    listeningScore: number | null
    writingScore: number | null
    speakingScore: number | null
  }[]
}
