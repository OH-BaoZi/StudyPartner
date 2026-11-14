import type { StudentProfile } from './learning'

export type AbilityScoreKey =
  | 'vocabularyScore'
  | 'grammarScore'
  | 'readingScore'
  | 'listeningScore'
  | 'writingScore'
  | 'speakingScore'

export interface AbilityDimension {
  key: AbilityScoreKey
  label: string
  color: string
  softColor: string
  route: string
  taskTypes: readonly string[]
  description: string
}

export interface AbilityNode extends AbilityDimension {
  score: number | null
}

export interface AbilityLearningRecord {
  id: number
  studentId: string
  taskType: string
  weakPoints?: string | string[] | null
  aiFeedback?: string | null
  createdAt?: string | null
}

export interface AbilityEvidence {
  kind: 'strength' | 'weakness'
  text: string
  source: string
  recordedAt?: string | null
  recordId?: number
}

export type KnowledgeState = 'strength' | 'weakness' | 'mixed' | 'unknown'

export interface AbilityKnowledgePoint {
  id: string
  label: string
  description: string
  state: KnowledgeState
  evidence: AbilityEvidence[]
}

export interface AbilityKnowledgeBranch extends AbilityNode {
  points: AbilityKnowledgePoint[]
}

export interface ProfileSnapshot extends StudentProfile {
  source?: string
}

export interface AbilityPlanSection {
  taskType: string
  totalCount: number
  completedCount: number
  inProgressCount?: number
}

export interface AbilityPlanProgress {
  plan: { id: number; planName: string }
  sections: AbilityPlanSection[]
  totalTasks: number
  completedTasks: number
  overallProgress: number
}
