<script setup lang="ts">
/** 咨询页布局：侧栏、消息气泡、模型选择、材料上传和引用抽屉。状态和请求在 useChatPage。 */
import ChatSidebar from '@/components/chat/ChatSidebar.vue'
import CitationDrawer from '@/components/chat/CitationDrawer.vue'
import { useChatPage } from '@/composables/useChatPage'

const {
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
  messagePanel,
  sidebarCollapsed,
  citationDrawerVisible,
  activeCitation,
  openCitation,
  showEmptyState,
  assistantDisplayContent,
  toggleSidebar,
  renderMarkdown,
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
} = useChatPage()
</script>

<template>
  <div class="chat-shell" :class="{ 'sidebar-collapsed': sidebarCollapsed }">
    <ChatSidebar
      v-show="!sidebarCollapsed"
      :sessions="sessions"
      :active-session-id="activeSessionId"
      :loading-sessions="loadingSessions"
      :display-name="userStore.displayName"
      :is-admin="userStore.isAdmin"
      @toggle="toggleSidebar"
      @new-chat="handleNewChat"
      @select="handleSelectSession"
      @delete="handleDeleteSession"
      @workbench="router.push('/workbench')"
      @law-library="router.push('/law-library')"
      @users="router.push('/users')"
      @logout="handleLogout"
    />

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
              <!-- 【学习】回答走 Markdown；markdown-it 关闭了 html，降低模型输出脚本的 XSS 面 -->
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
          <!-- 【学习】Enter 发送、Shift+Enter 换行；.exact 避免组合键误发 -->
          <div class="composer-bar">
            <div class="composer-left">
              <el-select
                v-model="selectedProviderId"
                placeholder="默认模型"
                class="model-select"
                :disabled="sending"
              >
                <!-- 【学习】yml 回落项的 id 为 null，这里映射成 0，和「走服务端默认」对齐 -->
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

    <CitationDrawer v-model="citationDrawerVisible" :citation="activeCitation" />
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

.main-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 16px 0;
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

  .hero {
    margin-top: 6vh;
  }
}
</style>
