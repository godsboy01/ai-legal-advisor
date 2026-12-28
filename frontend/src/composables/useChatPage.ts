/**
 * 聊天页状态与交互。从 ChatView 抽出，页面只负责组装布局。
 */
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import MarkdownIt from 'markdown-it'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  cancelStream,
  createSession,
  deleteSession,
  fetchMessages,
  fetchSessions,
  StreamAbortedError,
  StreamConflictError,
  StreamRateLimitError,
  streamMessage,
  type ChatMessage,
  type ChatSession,
  type LawCitation,
} from '@/api/chat'
import {
  deleteFile,
  downloadFile,
  fetchFiles,
  formatFileSize,
  uploadFile,
  type UserFile,
} from '@/api/file'
import {
  fetchLlmOptions,
  fetchLlmPreference,
  saveLlmPreference,
  type LlmProviderOption,
} from '@/api/llm'
import { useUserStore } from '@/stores/user'

export function useChatPage() {
const md = new MarkdownIt({
  html: false,
  linkify: true,
  breaks: true,
})

const examplePrompts = [
  '劳动合同被单方面解除，我可以主张哪些权利？',
  '租房合同到期房东不退押金怎么办？',
  '网购商品七天无理由退货被拒绝如何维权？',
  '公司长期不签劳动合同，可以要二倍工资吗？',
  '民间借贷约定年利率过高，法院会支持吗？',
]

const router = useRouter()
const userStore = useUserStore()

const SIDEBAR_COLLAPSED_KEY = 'chat-sidebar-collapsed'
const LAST_PROVIDER_KEY_PREFIX = 'chat-last-provider-id'

const sessions = ref<ChatSession[]>([])
const messages = ref<ChatMessage[]>([])
const activeSessionId = ref<number | null>(null)
const input = ref('')
const loadingSessions = ref(false)
const loadingMessages = ref(false)
const sending = ref(false)
const llmOptions = ref<LlmProviderOption[]>([])
/** 0 = yml/服务端默认；>0 = llm_provider.id */
const selectedProviderId = ref<number>(0)
/** 选项加载完成前不写本地，避免初始 0 覆盖上次选用的模型 */
let llmOptionsReady = false
/** 当前会话挂载的材料（Iter-4） */
const sessionFiles = ref<UserFile[]>([])
/** 防止快速切换会话时，旧的 list 请求回写覆盖当前会话材料 */
let sessionFilesLoadToken = 0
let messagesLoadToken = 0
const uploading = ref(false)
/** 当前正在流式输出的助手气泡临时 id（前端本地，落库后会被服务端 id 替换） */
const streamingAssistantId = ref<number | null>(null)
/**
 * 【学习】流式正文单独 ref：
 * 每来一段 delta 只改这一个字符串，Vue 响应式触发重绘 → 打字机效果。
 * 不把「正在生成」完全绑在 messages 数组上，避免中途 loadMessages 覆盖。
 */
const streamingContent = ref('')
/** 【学习】停止生成：abort() 停读流；同时应调 cancelStream 通知后端 */
const streamAbortController = ref<AbortController | null>(null)
const messagePanel = ref<HTMLElement | null>(null)
const sidebarCollapsed = ref(localStorage.getItem(SIDEBAR_COLLAPSED_KEY) === '1')

/** 参考依据原文抽屉 */
const citationDrawerVisible = ref(false)
const activeCitation = ref<LawCitation | null>(null)

const openCitation = (citation: LawCitation) => {
  activeCitation.value = citation
  citationDrawerVisible.value = true
}

const optionProviderId = (item: LlmProviderOption) => (item.id && item.id > 0 ? item.id : 0)

const lastProviderStorageKey = () => {
  const userId = userStore.profile?.id
  return userId != null ? `${LAST_PROVIDER_KEY_PREFIX}:${userId}` : LAST_PROVIDER_KEY_PREFIX
}

const readLastProviderId = (): number | null => {
  try {
    const raw = localStorage.getItem(lastProviderStorageKey())
    if (raw == null || raw === '') return null
    const parsed = Number(raw)
    return Number.isFinite(parsed) ? parsed : null
  } catch {
    return null
  }
}

const persistLastProviderId = (id: number) => {
  try {
    localStorage.setItem(lastProviderStorageKey(), String(id))
  } catch {
    // 隐私模式等写失败时不影响对话
  }
  if (id > 0) {
    void saveLlmPreference(id).catch(() => undefined)
  }
}

const resolvePreferredProviderId = (
  options: LlmProviderOption[],
  serverProviderId?: number | null,
): number => {
  if (
    serverProviderId != null &&
    serverProviderId > 0 &&
    options.some((item) => optionProviderId(item) === serverProviderId)
  ) {
    return serverProviderId
  }
  const last = readLastProviderId()
  if (last != null && options.some((item) => optionProviderId(item) === last)) {
    return last
  }
  const def = options.find((item) => item.isDefault) || options[0]
  return def ? optionProviderId(def) : 0
}

const showEmptyState = computed(() => messages.value.length === 0 && !sending.value)

const assistantDisplayContent = (msg: ChatMessage) => {
  // 【学习】正在生成的那条用 streamingContent；历史消息用 msg.content
  if (msg.id === streamingAssistantId.value) {
    return streamingContent.value || '思考中…'
  }
  return msg.content || ''
}

const toggleSidebar = () => {
  sidebarCollapsed.value = !sidebarCollapsed.value
  localStorage.setItem(SIDEBAR_COLLAPSED_KEY, sidebarCollapsed.value ? '1' : '0')
}

const renderMarkdown = (content: string) => md.render(content || '')

const scrollToBottom = async () => {
  await nextTick()
  if (messagePanel.value) {
    messagePanel.value.scrollTop = messagePanel.value.scrollHeight
  }
}

const loadSessions = async () => {
  loadingSessions.value = true
  try {
    sessions.value = await fetchSessions()
  } finally {
    loadingSessions.value = false
  }
}

const loadMessages = async (sessionId: number) => {
  // 【学习】快速切会话时丢弃过期响应，避免旧消息盖住当前会话
  const token = ++messagesLoadToken
  loadingMessages.value = true
  try {
    const rows = await fetchMessages(sessionId)
    if (token !== messagesLoadToken || activeSessionId.value !== sessionId) {
      return
    }
    messages.value = rows
    await scrollToBottom()
  } finally {
    if (token === messagesLoadToken) {
      loadingMessages.value = false
    }
  }
}

/** 仅切换到空白对话态，不落库 */
const handleNewChat = () => {
  if (sending.value) {
    ElMessage.warning('请等待当前回复完成')
    return
  }
  activeSessionId.value = null
  messages.value = []
  sessionFiles.value = []
  input.value = ''
}

const handleSelectSession = (sessionId: number) => {
  if (sending.value) {
    ElMessage.warning('请等待当前回复完成')
    return
  }
  if (activeSessionId.value === sessionId) {
    // 再次点击当前会话：强制刷新材料与消息（防止偶发空列表）
    void loadMessages(sessionId)
    void loadSessionFiles(sessionId)
    return
  }
  // 先清空，避免短暂显示上一会话材料；随后由 watch 按新 sessionId 拉取
  sessionFiles.value = []
  messages.value = []
  activeSessionId.value = sessionId
}

const handleDeleteSession = async (sessionId: number, event: Event) => {
  event.stopPropagation()
  try {
    await ElMessageBox.confirm('删除后无法恢复，确认删除该对话？', '删除对话', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }

  await deleteSession(sessionId)
  sessions.value = sessions.value.filter((item) => item.id !== sessionId)
  if (activeSessionId.value === sessionId) {
    handleNewChat()
  }
  ElMessage.success('已删除')
}

const loadSessionFiles = async (sessionId: number) => {
  const token = ++sessionFilesLoadToken
  try {
    const files = await fetchFiles(sessionId)
    if (token !== sessionFilesLoadToken || activeSessionId.value !== sessionId) {
      return
    }
    sessionFiles.value = files
  } catch (error) {
    if (token !== sessionFilesLoadToken || activeSessionId.value !== sessionId) {
      return
    }
    sessionFiles.value = []
    console.warn('加载会话材料失败', sessionId, error)
  }
}

const handleUploadRequest = async (options: { file: File }) => {
  if (sending.value) {
    ElMessage.warning('请等待当前回复完成')
    return
  }
  uploading.value = true
  try {
    const sessionId = await ensureSessionId()
    await uploadFile(options.file, sessionId)
    await loadSessionFiles(sessionId)
    ElMessage.success('材料已上传')
  } catch {
    // 错误已由 request 拦截器提示
  } finally {
    uploading.value = false
  }
}

const beforeUpload = (file: File) => {
  const max = 10 * 1024 * 1024
  if (file.size > max) {
    ElMessage.warning('文件过大，最大 10MB')
    return false
  }
  const name = file.name.toLowerCase()
  const ok = ['.pdf', '.png', '.jpg', '.jpeg', '.txt'].some((ext) => name.endsWith(ext))
  if (!ok) {
    ElMessage.warning('仅支持 pdf / png / jpg / txt')
    return false
  }
  return true
}

const handleDownloadFile = async (file: UserFile) => {
  try {
    await downloadFile(file)
  } catch {
    ElMessage.error('下载失败')
  }
}

const handleDeleteFile = async (file: UserFile) => {
  try {
    await ElMessageBox.confirm(`确认删除「${file.originalName}」？`, '删除材料', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteFile(file.id)
    sessionFiles.value = sessionFiles.value.filter((item) => item.id !== file.id)
    ElMessage.success('已删除')
  } catch {
    // ignore
  }
}

const fillPrompt = (text: string) => {
  input.value = text
}

const ensureSessionId = async (): Promise<number> => {
  if (activeSessionId.value) {
    return activeSessionId.value
  }
  const session = await createSession()
  sessions.value = [session, ...sessions.value]
  // 发送中写入 activeSessionId 时 watch 会跳过加载；此处不依赖 watch 拉材料
  activeSessionId.value = session.id
  return session.id
}

const handleStop = async () => {
  // 【学习】双通道停止：后端 cancel 标记 + 前端 Abort 读流
  const sessionId = activeSessionId.value
  const controller = streamAbortController.value
  if (!sending.value || sessionId == null) return
  try {
    await cancelStream(sessionId)
  } catch {
    // 后端取消失败时仍 abort 前端读取
  }
  controller?.abort()
}

/**
 * 【学习·发送一轮对话】
 * 1. ensureSessionId：没有会话先建（懒创建）
 * 2. 先往 messages 塞 user + 空 assistant 气泡（乐观 UI）
 * 3. streamMessage：onDelta 里追加 streamingContent
 * 4. 结束：fetchMessages 与 DB 对齐（拿到真实 messageId / status）
 */
const handleSend = async () => {
  const content = input.value.trim()
  if (!content || sending.value) return

  persistLastProviderId(selectedProviderId.value)
  sending.value = true
  let sessionId: number
  try {
    sessionId = await ensureSessionId()
  } catch {
    sending.value = false
    ElMessage.error('创建会话失败')
    return
  }

  const userMsg: ChatMessage = {
    id: Date.now(),
    sessionId,
    role: 'user',
    content,
    status: 'SUCCESS',
  }
  const assistantId = Date.now() + 1
  const assistantMsg: ChatMessage = {
    id: assistantId,
    sessionId,
    role: 'assistant',
    content: '',
    status: 'SUCCESS',
  }
  messages.value.push(userMsg, assistantMsg)
  streamingAssistantId.value = assistantId
  streamingContent.value = ''
  input.value = ''
  const controller = new AbortController()
  streamAbortController.value = controller
  await scrollToBottom()

  let finalStatus = 'SUCCESS'
  try {
    await streamMessage(
      sessionId,
      content,
      {
        onDelta: (delta) => {
          streamingContent.value += delta
          const index = messages.value.findIndex((item) => item.id === assistantId)
          if (index >= 0) {
            messages.value[index]!.content = streamingContent.value
          }
          void scrollToBottom()
        },
        onCitations: (items: LawCitation[]) => {
          const index = messages.value.findIndex((item) => item.id === assistantId)
          if (index >= 0) {
            messages.value[index]!.citations = items
          }
        },
        onDone: (status, citations) => {
          finalStatus = status || 'SUCCESS'
          if (citations?.length) {
            const index = messages.value.findIndex((item) => item.id === assistantId)
            if (index >= 0) {
              messages.value[index]!.citations = citations
            }
          }
        },
        onError: () => {
          finalStatus = 'FAILED'
          const index = messages.value.findIndex((item) => item.id === assistantId)
          if (index >= 0) {
            messages.value[index]!.status = 'FAILED'
          }
        },
      },
      controller.signal,
      selectedProviderId.value > 0 ? selectedProviderId.value : null,
    )
    await loadSessions()
    if (finalStatus === 'CANCELLED') {
      ElMessage.info('已停止生成')
    }
  } catch (error) {
    const index = messages.value.findIndex((item) => item.id === assistantId)
    if (error instanceof StreamConflictError) {
      if (index >= 0) {
        messages.value.splice(index, 1)
        const userIndex = messages.value.findIndex((item) => item.id === userMsg.id)
        if (userIndex >= 0) messages.value.splice(userIndex, 1)
      }
      ElMessage.warning(error.message)
    } else if (error instanceof StreamRateLimitError) {
      if (index >= 0) {
        messages.value.splice(index, 1)
        const userIndex = messages.value.findIndex((item) => item.id === userMsg.id)
        if (userIndex >= 0) messages.value.splice(userIndex, 1)
      }
      ElMessage.warning(error.message)
    } else if (error instanceof StreamAbortedError) {
      if (index >= 0) {
        messages.value[index]!.status = 'CANCELLED'
        messages.value[index]!.content = streamingContent.value || '（已停止生成）'
      }
      ElMessage.info('已停止生成')
    } else {
      if (index >= 0) {
        messages.value[index]!.status = 'FAILED'
        if (!messages.value[index]!.content) {
          messages.value[index]!.content =
            error instanceof Error ? error.message : '发送失败'
        }
      }
      ElMessage.error('回复生成失败')
    }
  } finally {
    const finalContent = streamingContent.value
    streamingAssistantId.value = null
    streamingContent.value = ''
    streamAbortController.value = null
    sending.value = false
    try {
      const latest = await fetchMessages(sessionId)
      if (latest.length) {
        messages.value = latest
      } else if (finalContent) {
        const index = messages.value.findIndex((item) => item.id === assistantId)
        if (index >= 0) {
          messages.value[index]!.content = finalContent
          if (finalStatus === 'CANCELLED') {
            messages.value[index]!.status = 'CANCELLED'
          }
        }
      }
      await scrollToBottom()
    } catch {
      // 同步失败不影响已展示的流式内容
    }
    // 发送期间若创建了会话，watch 可能跳过材料加载；结束后补拉一次
    if (activeSessionId.value === sessionId) {
      void loadSessionFiles(sessionId)
    }
  }
}

const handleLogout = async () => {
  userStore.logout()
  await router.push('/login')
}

watch(activeSessionId, (id) => {
  // 发送中会 createSession 并写入 activeSessionId，此时不能 loadMessages，否则冲掉流式气泡
  if (sending.value) return
  if (id != null) {
    void loadMessages(id)
    void loadSessionFiles(id)
  } else {
    messages.value = []
    sessionFiles.value = []
  }
})

/** 发送结束后：补执行发送期间被跳过的会话材料/消息加载 */
watch(sending, (now, was) => {
  if (was && !now && activeSessionId.value != null) {
    void loadSessionFiles(activeSessionId.value)
  }
})

watch(selectedProviderId, (id) => {
  if (!llmOptionsReady) return
  persistLastProviderId(id)
})

onMounted(async () => {
  await userStore.loadProfile().catch(() => undefined)
  await loadSessions()
  try {
    llmOptions.value = await fetchLlmOptions()
    const preference = await fetchLlmPreference().catch(() => ({ providerId: null }))
    selectedProviderId.value = resolvePreferredProviderId(llmOptions.value, preference.providerId)
    llmOptionsReady = true
    persistLastProviderId(selectedProviderId.value)
  } catch {
    llmOptions.value = []
  }
  // 默认进入空白对话态，不自动建库
  activeSessionId.value = null
  messages.value = []
})

onUnmounted(() => {
  if (sending.value && activeSessionId.value != null) {
    void cancelStream(activeSessionId.value).catch(() => undefined)
  }
  streamAbortController.value?.abort()
})
  return {
    router,
    userStore,
    examplePrompts,
    sessions,
    messages,
    activeSessionId,
    input,
    loadingSessions,
    loadingMessages,
    sending,
    llmOptions,
    selectedProviderId,
    sessionFiles,
    uploading,
    streamingAssistantId,
    streamingContent,
    messagePanel,
    sidebarCollapsed,
    citationDrawerVisible,
    activeCitation,
    openCitation,
    showEmptyState,
    assistantDisplayContent,
    toggleSidebar,
    renderMarkdown,
    loadSessions,
    handleNewChat,
    handleSelectSession,
    handleDeleteSession,
    handleUploadRequest,
    beforeUpload,
    handleDownloadFile,
    handleDeleteFile,
    fillPrompt,
    handleStop,
    handleSend,
    handleLogout,
    formatFileSize,
  }
}
