import type { ChatHistory, ChatResponse, ChatSession } from '@/types/learning'
import type { ChatStreamPayload } from '@/composables/useChatStream'

export const chatAPI: {
  cancel(requestId: string): Promise<{ cancelled: boolean }>
  sendMessage(data: ChatStreamPayload, config?: { signal?: AbortSignal }): Promise<ChatResponse>
  sendStream(data: ChatStreamPayload, handlers?: {
    onPhase?: (phase: string) => void
    onToken?: (token: string) => void
    onDone?: (response: ChatResponse) => void
    onComplete?: (response: ChatResponse) => void
  }, options?: { signal?: AbortSignal }): Promise<ChatResponse>
  uploadFile(data: FormData): Promise<ChatResponse>
  getHistory(sessionId: string): Promise<ChatHistory[]>
  getSessions(studentId: string): Promise<ChatSession[]>
}
