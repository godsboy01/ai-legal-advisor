<script setup lang="ts">
/**
 * 【学习·聊天页 / 打字机 UI】
 * 数据流：
 *   handleSend → streamMessage(onDelta) → streamingContent += delta → 模板重渲染
 * 历史：
 *   点侧栏会话 → loadMessages(fetchMessages) → 从 DB 灌进 messages
 * 注意：
 *   发送中不要因 activeSessionId 变化去 loadMessages，否则会冲掉正在打的字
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
import { fetchLlmOptions, type LlmProviderOption } from '@/api/llm'
import { useUserStore } from '@/stores/user'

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
    const preservedCitations =
      messages.value.find((item) => item.id === assistantId)?.citations ?? []
    streamingAssistantId.value = null
    streamingContent.value = ''
    streamAbortController.value = null
    sending.value = false
    try {
      const latest = await fetchMessages(sessionId)
      if (latest.length) {
        // Iter-5：引用未落库，刷新历史后把本轮 citations 贴回最后一条助手消息
        if (preservedCitations.length) {
          for (let i = latest.length - 1; i >= 0; i--) {
            const item = latest[i]
            if (item?.role === 'assistant') {
              item.citations = preservedCitations
              break
            }
          }
        }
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

onMounted(async () => {
  await userStore.loadProfile().catch(() => undefined)
  await loadSessions()
  try {
    llmOptions.value = await fetchLlmOptions()
    const def = llmOptions.value.find((item) => item.isDefault) || llmOptions.value[0]
    selectedProviderId.value = def?.id && def.id > 0 ? def.id : 0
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
</script>

<template>
  <div class="chat-shell" :class="{ 'sidebar-collapsed': sidebarCollapsed }">
    <aside v-show="!sidebarCollapsed" class="sidebar">
      <div class="sidebar-top">
        <button class="icon-btn" type="button" title="隐藏侧边栏" @click="toggleSidebar">
          <el-icon :size="18"><Fold /></el-icon>
        </button>
        <div class="brand-row">
          <img class="brand-logo" src="/logo.svg" alt="法律顾问" width="32" height="32" />
          <div>
            <div class="brand">法律顾问</div>
            <div class="user">{{ userStore.displayName }}</div>
          </div>
        </div>
      </div>

      <button class="new-chat-btn" type="button" @click="handleNewChat">
        <el-icon><Plus /></el-icon>
        <span>新对话</span>
      </button>

      <div class="history-label">历史对话</div>
      <div v-loading="loadingSessions" class="session-list">
        <div
          v-for="item in sessions"
          :key="item.id"
          class="session-item"
          :class="{ active: item.id === activeSessionId }"
          @click="handleSelectSession(item.id)"
        >
          <span class="session-title">{{ item.title }}</span>
          <button
            class="delete-btn"
            type="button"
            title="删除"
            @click="handleDeleteSession(item.id, $event)"
          >
            <el-icon><Delete /></el-icon>
          </button>
        </div>
        <div v-if="!sessions.length" class="empty">暂无历史，发送第一条消息后会出现在这里</div>
      </div>

      <div class="sidebar-footer">
        <button
          v-if="userStore.isAdmin"
          class="footer-btn"
          type="button"
          @click="router.push('/workbench')"
        >
          LLM 工作台
        </button>
        <button class="footer-btn" type="button" @click="router.push('/law-library')">法律文献</button>
        <button
          v-if="userStore.isAdmin"
          class="footer-btn"
          type="button"
          @click="router.push('/users')"
        >
          人员管理
        </button>
        <button class="footer-btn ghost" type="button" @click="handleLogout">退出登录</button>
      </div>
    </aside>

    <main class="main">
      <header v-if="sidebarCollapsed" class="main-toolbar">
        <button class="icon-btn surface" type="button" title="打开侧边栏" @click="toggleSidebar">
          <el-icon :size="18"><Menu /></el-icon>
        </button>
      </header>

      <div ref="messagePanel" v-loading="loadingMessages" class="main-body">
        <section v-if="showEmptyState" class="hero">
          <h1>我是法律顾问</h1>
          <p>可以帮你梳理法律问题、分析风险点，并给出一般性建议。</p>
          <div class="chips">
            <button
              v-for="item in examplePrompts"
              :key="item"
              type="button"
              class="chip"
              @click="fillPrompt(item)"
            >
              {{ item }}
            </button>
          </div>
        </section>

        <section v-else class="messages">
          <div
            v-for="msg in messages"
            :key="msg.id"
            class="bubble"
            :class="[
              msg.role,
              {
                failed: msg.status === 'FAILED',
                streaming: msg.id === streamingAssistantId,
              },
            ]"
          >
            <div class="role">{{ msg.role === 'user' ? '我' : '顾问' }}</div>
            <template v-if="msg.role === 'assistant'">
              <div class="content md" v-html="renderMarkdown(assistantDisplayContent(msg))" />
              <span
                v-if="msg.id === streamingAssistantId"
                class="stream-cursor"
                aria-hidden="true"
              />
              <div v-if="msg.citations?.length" class="citations">
                <div class="citations-title">参考依据（与回答中的 [1][2]… 对应）</div>
                <ul>
                  <li v-for="(c, idx) in msg.citations" :key="c.id">
                    <button class="cite-btn" type="button" @click="openCitation(c)">
                      <span class="cite-index">[{{ idx + 1 }}]</span>
                      <span class="cite-title">{{ c.title }}</span>
                      <span class="cite-source">{{ c.source }}</span>
                      <span class="cite-action">查看原文</span>
                    </button>
                  </li>
                </ul>
              </div>
            </template>
            <div v-else class="content">{{ msg.content }}</div>
          </div>
        </section>
      </div>

      <footer class="composer-wrap">
        <div v-if="sessionFiles.length" class="file-strip">
          <div v-for="file in sessionFiles" :key="file.id" class="file-chip">
            <button class="file-name" type="button" :title="file.originalName" @click="handleDownloadFile(file)">
              {{ file.originalName }}
            </button>
            <span class="file-size">{{ formatFileSize(file.sizeBytes) }}</span>
            <button class="file-del" type="button" title="删除" @click="handleDeleteFile(file)">×</button>
          </div>
        </div>
        <div class="composer">
          <el-input
            v-model="input"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 6 }"
            resize="none"
            placeholder="给法律顾问发送消息"
            :disabled="sending"
            @keydown.enter.exact.prevent="handleSend"
          />
          <div class="composer-bar">
            <div class="composer-left">
              <el-select
                v-model="selectedProviderId"
                placeholder="默认模型"
                class="model-select"
                :disabled="sending"
              >
                <el-option
                  v-for="item in llmOptions"
                  :key="item.id == null ? 'fallback' : item.id"
                  :label="`${item.name} · ${item.model}`"
                  :value="item.id && item.id > 0 ? item.id : 0"
                />
              </el-select>
              <el-upload
                :show-file-list="false"
                :http-request="handleUploadRequest"
                :before-upload="beforeUpload"
                :disabled="sending || uploading"
                accept=".pdf,.png,.jpg,.jpeg,.txt"
              >
                <el-button round :loading="uploading" :disabled="sending">上传材料</el-button>
              </el-upload>
              <span class="tip">pdf / 图片 / txt · ≤10MB</span>
            </div>
            <div class="composer-actions">
              <el-button v-if="sending" round @click="handleStop">停止生成</el-button>
              <el-button
                type="primary"
                round
                :loading="sending"
                :disabled="!input.trim() || sending"
                @click="handleSend"
              >
                发送
              </el-button>
            </div>
          </div>
        </div>
        <div class="disclaimer">内容仅供一般性参考，不构成正式法律意见</div>
      </footer>
    </main>

    <el-drawer
      v-model="citationDrawerVisible"
      title="引用原文"
      size="480px"
      destroy-on-close
    >
      <template v-if="activeCitation">
        <h3 class="cite-drawer-title">{{ activeCitation.title }}</h3>
        <p class="cite-drawer-source">{{ activeCitation.source }}</p>
        <pre class="cite-drawer-body">{{ activeCitation.content || '暂无原文内容' }}</pre>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.chat-shell {
  display: grid;
  grid-template-columns: 260px 1fr;
  height: 100vh;
  height: 100dvh;
  overflow: hidden;
  background: #f7f8fa;
  color: #1f2329;
  transition: grid-template-columns 0.22s ease;
}

.chat-shell.sidebar-collapsed {
  grid-template-columns: 1fr;
}

.sidebar {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 16px 12px;
  background: #f0f2f5;
  border-right: 1px solid #e5e7eb;
  min-width: 0;
  min-height: 0;
  height: 100%;
  overflow: hidden;
}

.sidebar-top {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  width: 100%;
}

.icon-btn {
  flex-shrink: 0;
  width: 36px;
  height: 36px;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: #475467;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.icon-btn:hover {
  background: #e8ebf0;
  color: #1f2329;
}

.icon-btn.surface {
  background: #fff;
  border: 1px solid #e5e7eb;
}

.brand-row {
  flex: 1;
  min-width: 0;
  padding: 2px 4px 0;
  display: flex;
  align-items: center;
  gap: 10px;
}

.brand-logo {
  flex-shrink: 0;
  border-radius: 8px;
}

.brand {
  font-size: 16px;
  font-weight: 700;
}

.user {
  margin-top: 4px;
  font-size: 12px;
  color: #667085;
}

.new-chat-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  width: 100%;
  border: 1px solid #d0d5dd;
  background: #fff;
  border-radius: 999px;
  padding: 10px 12px;
  cursor: pointer;
  font-size: 14px;
}

.new-chat-btn:hover {
  border-color: #4f6ef7;
  color: #4f6ef7;
}

.main-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 16px 0;
}

.history-label {
  padding: 4px 8px 0;
  font-size: 12px;
  color: #98a2b3;
}

.session-list {
  flex: 1;
  min-height: 0;
  overflow: auto;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.session-item {
  display: flex;
  align-items: center;
  gap: 8px;
  border-radius: 10px;
  padding: 10px 10px;
  cursor: pointer;
}

.session-item:hover,
.session-item.active {
  background: #e8ebf0;
}

.session-title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
}

.delete-btn {
  opacity: 0;
  border: 0;
  background: transparent;
  color: #98a2b3;
  cursor: pointer;
  display: inline-flex;
  padding: 2px;
  border-radius: 6px;
}

.session-item:hover .delete-btn,
.session-item.active .delete-btn {
  opacity: 1;
}

.delete-btn:hover {
  color: #f04438;
  background: rgba(240, 68, 56, 0.08);
}

.empty {
  color: #98a2b3;
  font-size: 12px;
  padding: 8px;
  line-height: 1.5;
}

.sidebar-footer {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding-top: 8px;
  flex-shrink: 0;
}

.footer-btn {
  border: 0;
  border-radius: 10px;
  padding: 10px 12px;
  background: #fff;
  cursor: pointer;
  text-align: left;
}

.footer-btn.ghost {
  background: transparent;
  color: #667085;
}

.footer-btn:hover {
  background: #e8ebf0;
}

.main {
  display: grid;
  grid-template-rows: auto 1fr auto;
  min-width: 0;
  min-height: 0;
  height: 100%;
  overflow: hidden;
}

.chat-shell:not(.sidebar-collapsed) .main {
  grid-template-rows: 1fr auto;
}

.main-body {
  min-height: 0;
  overflow: auto;
  padding: 24px 16px 8px;
}

.hero {
  max-width: 760px;
  margin: 12vh auto 0;
  text-align: center;
}

.hero h1 {
  margin: 0;
  font-size: 34px;
  font-weight: 700;
  letter-spacing: 0.02em;
}

.hero p {
  margin: 14px auto 0;
  max-width: 560px;
  color: #667085;
  line-height: 1.6;
}

.chips {
  margin-top: 28px;
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
}

.chip {
  max-width: 320px;
  border: 1px solid #e5e7eb;
  background: #fff;
  border-radius: 14px;
  padding: 12px 14px;
  text-align: left;
  cursor: pointer;
  font-size: 13px;
  color: #344054;
  line-height: 1.45;
}

.chip:hover {
  border-color: #b8c4ff;
  background: #f5f7ff;
}

.messages {
  max-width: 820px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding-bottom: 12px;
}

.bubble {
  max-width: min(720px, 92%);
  padding: 12px 14px;
  border-radius: 14px;
  background: #fff;
  border: 1px solid #eef0f3;
}

.bubble.user {
  align-self: flex-end;
  background: #eef3ff;
  border-color: #d9e3ff;
}

.bubble.assistant {
  align-self: flex-start;
}

.bubble.failed {
  border-color: #f5a3a3;
}

.composer-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.composer-left {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  flex-wrap: wrap;
}

.model-select {
  width: 200px;
}

.file-strip {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 10px;
}

.file-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
  padding: 4px 8px 4px 10px;
  border-radius: 999px;
  background: #eef2ff;
  color: #3730a3;
  font-size: 12px;
}

.file-name {
  border: 0;
  background: transparent;
  color: inherit;
  cursor: pointer;
  max-width: 180px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  padding: 0;
}

.file-size {
  color: #6366f1;
  opacity: 0.85;
}

.file-del {
  border: 0;
  background: transparent;
  color: #6366f1;
  cursor: pointer;
  font-size: 14px;
  line-height: 1;
  padding: 0 2px;
}

.bubble.streaming .content.md {
  display: inline;
}

.stream-cursor {
  display: inline-block;
  width: 8px;
  height: 1.05em;
  margin-left: 2px;
  vertical-align: text-bottom;
  background: #4f6ef7;
  animation: stream-blink 0.9s steps(1) infinite;
}

.citations {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed #e5e7eb;
  font-size: 12px;
  color: #475467;
}

.citations-title {
  font-weight: 600;
  margin-bottom: 6px;
  color: #344054;
}

.citations ul {
  margin: 0;
  padding: 0;
  list-style: none;
}

.citations li {
  margin-bottom: 6px;
}

.cite-btn {
  display: block;
  width: 100%;
  text-align: left;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  background: #fafbfc;
  padding: 8px 10px;
  cursor: pointer;
  transition: border-color 0.15s ease, background 0.15s ease;
}

.cite-btn:hover {
  border-color: #b7c4d8;
  background: #f3f6fa;
}

.cite-index {
  display: inline-block;
  margin-right: 6px;
  color: #3b82f6;
  font-weight: 700;
}

.cite-title {
  display: inline;
  color: #1f2329;
  font-weight: 600;
}

.cite-source {
  display: block;
  margin-top: 2px;
  color: #98a2b3;
  font-size: 11px;
}

.cite-action {
  display: inline-block;
  margin-top: 6px;
  font-size: 12px;
  color: #3b6fd8;
}

.cite-drawer-title {
  margin: 0 0 8px;
  font-size: 16px;
  line-height: 1.4;
}

.cite-drawer-source {
  margin: 0 0 16px;
  color: #667085;
  font-size: 13px;
}

.cite-drawer-body {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: ui-sans-serif, system-ui, sans-serif;
  font-size: 14px;
  line-height: 1.7;
  color: #1f2937;
}

@keyframes stream-blink {
  50% {
    opacity: 0;
  }
}

.role {
  font-size: 12px;
  color: #98a2b3;
  margin-bottom: 6px;
}

.content {
  white-space: pre-wrap;
  line-height: 1.65;
}

.content.md {
  white-space: normal;
  overflow-wrap: anywhere;
}

.content.md :deep(p) {
  margin: 0 0 0.55em;
}

.content.md :deep(p:last-child) {
  margin-bottom: 0;
}

.content.md :deep(pre) {
  overflow-x: auto;
  max-width: 100%;
}

.content.md :deep(code) {
  word-break: break-word;
}

.composer-wrap {
  padding: 8px 16px 18px;
}

.composer {
  max-width: 820px;
  margin: 0 auto;
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 18px;
  padding: 12px 14px 10px;
  box-shadow: 0 8px 24px rgba(16, 24, 40, 0.04);
}

.composer-bar {
  margin-top: 8px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.tip {
  font-size: 12px;
  color: #98a2b3;
}

.disclaimer {
  max-width: 820px;
  margin: 10px auto 0;
  text-align: center;
  font-size: 12px;
  color: #98a2b3;
}

@media (max-width: 860px) {
  .chat-shell:not(.sidebar-collapsed) {
    grid-template-columns: 1fr;
    grid-template-rows: minmax(0, 40vh) 1fr;
  }

  .sidebar {
    border-right: 0;
    border-bottom: 1px solid #e5e7eb;
    height: auto;
    max-height: 40vh;
  }

  .hero {
    margin-top: 6vh;
  }
}
</style>
