import type { ChatEvent } from '../types'

export interface StreamHandlers {
  onMeta?: (conversationId: string) => void
  onDelta?: (content: string) => void
  onDone?: () => void
  onError?: (message: string) => void
}

/**
 * 用 fetch + ReadableStream 消费 POST SSE。
 * 原生 EventSource 只支持 GET，无法携带 JSON 请求体，所以这里手写解析器。
 */
export async function streamChat(
  payload: { message: string; conversationId: string },
  handlers: StreamHandlers,
  signal: AbortSignal,
): Promise<void> {
  const response = await fetch('/api/chat/stream', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
    },
    body: JSON.stringify(payload),
    signal,
  })

  if (!response.ok) {
    const text = await response.text()
    throw new Error(`请求失败（${response.status}）：${text.slice(0, 200)}`)
  }
  if (!response.body) {
    throw new Error('当前浏览器不支持流式响应')
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''

  const dispatch = (raw: string) => {
    let eventName = 'message'
    const dataLines: string[] = []
    for (const line of raw.split('\n')) {
      if (line.startsWith('event:')) {
        eventName = line.slice(6).trim()
      } else if (line.startsWith('data:')) {
        dataLines.push(line.slice(5).trimStart())
      }
    }
    if (!dataLines.length) return

    const data = dataLines.join('\n')
    let event: ChatEvent
    try {
      event = JSON.parse(data) as ChatEvent
    } catch {
      return
    }

    const type = event.type || eventName
    if (type === 'meta' && event.conversationId) {
      handlers.onMeta?.(event.conversationId)
    } else if (type === 'delta' && event.content) {
      handlers.onDelta?.(event.content)
    } else if (type === 'done') {
      handlers.onDone?.()
    } else if (type === 'error') {
      handlers.onError?.(event.message || 'AI 服务异常')
    }
  }

  while (true) {
    const { value, done } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })

    let separator = buffer.match(/\r?\n\r?\n/)
    while (separator && separator.index !== undefined) {
      const chunk = buffer.slice(0, separator.index)
      buffer = buffer.slice(separator.index + separator[0].length)
      if (chunk.trim()) dispatch(chunk)
      separator = buffer.match(/\r?\n\r?\n/)
    }
  }

  buffer += decoder.decode()
  if (buffer.trim()) dispatch(buffer)
}
