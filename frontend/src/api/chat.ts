/**
 * 会话 / 消息 API 与 SSE 流式客户端。
 *
 * 【学习·打字机数据从哪来】
 * 1) 普通接口（axios）：列表、建会话、拉历史 —— 走 request.ts
 * 2) 流式接口（fetch）：streamMessage —— 必须自己读 ReadableStream
 *    原因：axios 默认倾向整包响应，不适合「边到边渲染」
 *
 * SSE 事件约定（与后端 ChatService 一致）：
 *   event:delta     → 增量文本（打字机每一跳）
 *   event:citations → 回答完成后的参考依据（闲聊或未命中时不推）
 *   event:done      → 结束，data 含 status=SUCCESS|CANCELLED
 *   event:error     → 失败
 */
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
  /** SUCCESS | FAILED | CANCELLED */
  status?: string
  createdAt?: string
  /** 本轮法规引用；历史接口会带回已落库的 citations */
  citations?: LawCitation[]
}

/** Iter-5 法规引用（含可查看原文） */
export interface LawCitation {
  id: string
  title: string
  source: string
  /** 命中切片正文，供点击查看 */
  content?: string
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

/** 【学习】打开历史会话时拉消息；历史在 DB，不在 SSE 连接里 */
export function fetchMessages(sessionId: number) {
  return getData(request.get<ApiResult<ChatMessage[]>>(`/api/v1/sessions/${sessionId}/messages`))
}

export function sendMessage(sessionId: number, content: string) {
  return getData(
    request.post<ApiResult<ChatMessage>>(`/api/v1/sessions/${sessionId}/messages`, { content }),
  )
}

/** 【学习】主动停止生成（波次 A）；前端 Abort 之外还要通知后端置 cancel 标记 */
export function cancelStream(sessionId: number) {
  return getData(request.post<ApiResult<null>>(`/api/v1/sessions/${sessionId}/messages/cancel`))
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

/** Spring 有时把字符串写成 JSON："你好"，这里剥掉引号得到纯文本 */
function unwrapSseData(raw: string): string {
  const data = raw.trim()
  if (!data) return ''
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

/** 同会话正在生成时后端返回 409 */
export class StreamConflictError extends Error {
  constructor(message: string) {
    super(message)
    this.name = 'StreamConflictError'
  }
}

/** 【学习·波次 C】用户分钟配额用尽时后端返回 429 */
export class StreamRateLimitError extends Error {
  constructor(message: string) {
    super(message)
    this.name = 'StreamRateLimitError'
  }
}

/** 用户点停止 / AbortController.abort() */
export class StreamAbortedError extends Error {
  constructor() {
    super('aborted')
    this.name = 'StreamAbortedError'
  }
}

/**
 * 【学习·SSE 收流核心】
 * - fetch + response.body.getReader()：按 TCP 分片读，不是等整份 JSON
 * - 用 buffer 拼不完整帧，按 SSE 规范用空行 \\n\\n 拆事件
 * - onDelta 每调一次，ChatView 就往 streamingContent 追加一次 → 打字机观感
 * - signal：配合 AbortController，停止读流（并应同时调 cancelStream）
 */
export async function streamMessage(
  sessionId: number,
  content: string,
  handlers: {
    onDelta: (text: string) => void
    onCitations?: (items: LawCitation[]) => void
    onDone?: (status?: string, citations?: LawCitation[]) => void
    onError?: (message: string) => void
  },
  signal?: AbortSignal,
  providerId?: number | null,
) {
  const body: { content: string; providerId?: number } = { content }
  if (providerId != null) {
    body.providerId = providerId
  }
  const response = await fetch(`/api/v1/sessions/${sessionId}/messages/stream`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      Authorization: `Bearer ${readPersistedToken()}`,
    },
    body: JSON.stringify(body),
    signal,
  })

  if (!response.ok || !response.body) {
    const text = await response.text()
    if (response.status === 409) {
      try {
        const json = JSON.parse(text) as { message?: string }
        throw new StreamConflictError(json.message || '当前会话正在生成回复，请稍候')
      } catch (e) {
        if (e instanceof StreamConflictError) throw e
        throw new StreamConflictError('当前会话正在生成回复，请稍候')
      }
    }
    if (response.status === 429) {
      try {
        const json = JSON.parse(text) as { message?: string }
        throw new StreamRateLimitError(json.message || '请求过于频繁，请稍后再试')
      } catch (e) {
        if (e instanceof StreamRateLimitError) throw e
        throw new StreamRateLimitError('请求过于频繁，请稍后再试')
      }
    }
    throw new Error(text || `流式请求失败(${response.status})`)
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  // 【学习】TCP 分包可能把半个 SSE 事件切开，必须用 buffer 拼到完整「事件块」再解析
  let buffer = ''
  let finished = false
  let doneStatus = 'SUCCESS'
  let lastCitations: LawCitation[] = []

  const consumeBlock = (chunk: string) => {
    const lines = chunk.split('\n')
    let event = 'message'
    const dataLines: string[] = []
    for (const line of lines) {
      if (line.startsWith('event:')) {
        event = line.slice(6).trim()
      } else if (line.startsWith('data:')) {
        // SSE：data 后可有一个可选空格
        dataLines.push(line.slice(5).replace(/^ /, ''))
      }
    }
    const data = dataLines.join('\n')
    if (!data && event !== 'done') return

    if (event === 'delta') {
      const text = unwrapSseData(data)
      if (text) handlers.onDelta(text)
    } else if (event === 'citations') {
      try {
        const parsed = JSON.parse(data) as LawCitation[]
        lastCitations = Array.isArray(parsed) ? parsed : []
        handlers.onCitations?.(lastCitations)
      } catch {
        // ignore malformed citations
      }
    } else if (event === 'done') {
      finished = true
      try {
        const parsed = JSON.parse(data) as { status?: string; citations?: LawCitation[] }
        doneStatus = parsed.status || 'SUCCESS'
        if (Array.isArray(parsed.citations)) {
          lastCitations = parsed.citations
        }
      } catch {
        doneStatus = 'SUCCESS'
      }
      handlers.onDone?.(doneStatus, lastCitations)
    } else if (event === 'error') {
      finished = true
      handlers.onError?.(data)
    }
  }

  try {
    while (true) {
      if (signal?.aborted) {
        await reader.cancel()
        throw new StreamAbortedError()
      }
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      buffer = buffer.replace(/\r\n/g, '\n')
      // 【学习】SSE 事件之间用空行分隔；最后一个可能不完整，留在 buffer
      const chunks = buffer.split('\n\n')
      buffer = chunks.pop() || ''
      for (const chunk of chunks) {
        if (chunk.trim()) consumeBlock(chunk)
      }
    }
  } catch (error) {
    if (signal?.aborted || (error instanceof DOMException && error.name === 'AbortError')) {
      throw new StreamAbortedError()
    }
    throw error
  }

  if (buffer.trim()) {
    consumeBlock(buffer)
  }
  // 【学习】连接提前结束但没收到 done 时仍走 onDone，避免界面一直停在生成中
  if (!finished) {
    handlers.onDone?.(doneStatus, lastCitations)
  }
}
