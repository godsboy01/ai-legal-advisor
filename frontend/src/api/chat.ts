import request, { getData, type ApiResult } from '@/utils/request'

export interface ChatSession {
  id: number
  title: string
  createdAt?: string
  updatedAt?: string
}

export interface ChatMessage {
  id: number
  sessionId: number
  role: 'user' | 'assistant' | 'system' | string
  content: string
  status?: string
  createdAt?: string
}

export function fetchSessions() {
  return getData(request.get<ApiResult<ChatSession[]>>('/api/v1/sessions'))
}

export function createSession(title?: string) {
  return getData(
    request.post<ApiResult<ChatSession>>('/api/v1/sessions', title ? { title } : {}),
  )
}

export function deleteSession(sessionId: number) {
  return getData(request.delete<ApiResult<null>>(`/api/v1/sessions/${sessionId}`))
}

export function fetchMessages(sessionId: number) {
  return getData(request.get<ApiResult<ChatMessage[]>>(`/api/v1/sessions/${sessionId}/messages`))
}

export function sendMessage(sessionId: number, content: string) {
  return getData(
    request.post<ApiResult<ChatMessage>>(`/api/v1/sessions/${sessionId}/messages`, { content }),
  )
}

function readPersistedToken(): string {
  try {
    const raw = localStorage.getItem('ai-legal-advisor-user')
    if (!raw) return ''
    return (JSON.parse(raw) as { token?: string }).token || ''
  } catch {
    return ''
  }
}

function unwrapSseData(raw: string): string {
  const data = raw.trim()
  if (!data) return ''
  // Spring 默认可能把字符串写成 JSON："你好"
  if (
    (data.startsWith('"') && data.endsWith('"')) ||
    (data.startsWith("'") && data.endsWith("'"))
  ) {
    try {
      const parsed = JSON.parse(data)
      if (typeof parsed === 'string') return parsed
    } catch {
      // ignore
    }
  }
  return data
}

/**
 * SSE 流式发送；通过回调追加增量文本，便于前端打字机渲染。
 */
export async function streamMessage(
  sessionId: number,
  content: string,
  handlers: {
    onDelta: (text: string) => void
    onDone?: () => void
    onError?: (message: string) => void
  },
) {
  const response = await fetch(`/api/v1/sessions/${sessionId}/messages/stream`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      Authorization: `Bearer ${readPersistedToken()}`,
    },
    body: JSON.stringify({ content }),
  })

  if (!response.ok || !response.body) {
    const text = await response.text()
    throw new Error(text || `流式请求失败(${response.status})`)
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  let finished = false

  const consumeBlock = (chunk: string) => {
    const lines = chunk.split('\n')
    let event = 'message'
    const dataLines: string[] = []
    for (const line of lines) {
      if (line.startsWith('event:')) {
        event = line.slice(6).trim()
      } else if (line.startsWith('data:')) {
        // SSE 规范：data 后可有一个可选空格
        dataLines.push(line.slice(5).replace(/^ /, ''))
      }
    }
    const data = dataLines.join('\n')
    if (!data && event !== 'done') return

    if (event === 'delta') {
      const text = unwrapSseData(data)
      if (text) handlers.onDelta(text)
    } else if (event === 'done') {
      finished = true
      handlers.onDone?.()
    } else if (event === 'error') {
      finished = true
      handlers.onError?.(data)
    }
  }

  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })

    // 兼容 \n\n 与 \r\n\r\n 分隔
    buffer = buffer.replace(/\r\n/g, '\n')
    const chunks = buffer.split('\n\n')
    buffer = chunks.pop() || ''
    for (const chunk of chunks) {
      if (chunk.trim()) consumeBlock(chunk)
    }
  }

  if (buffer.trim()) {
    consumeBlock(buffer)
  }
  if (!finished) {
    handlers.onDone?.()
  }
}
