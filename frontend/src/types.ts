export type ChatEventType = 'meta' | 'delta' | 'done' | 'error'

export interface ChatEvent {
  type: ChatEventType
  content?: string
  conversationId?: string
  message?: string
}

export interface ChatMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  streaming?: boolean
  error?: boolean
}

export interface Conversation {
  id: string
  title: string
  messages: ChatMessage[]
  createdAt: number
}
