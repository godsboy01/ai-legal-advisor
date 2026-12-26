<script setup lang="ts">
import type { ChatSession } from '@/api/chat'

defineProps<{
  sessions: ChatSession[]
  activeSessionId: number | null
  loadingSessions: boolean
  displayName: string
  isAdmin: boolean
}>()

const emit = defineEmits<{
  toggle: []
  newChat: []
  select: [sessionId: number]
  delete: [sessionId: number, event: Event]
  workbench: []
  lawLibrary: []
  users: []
  logout: []
}>()
</script>

<template>
  <aside class="sidebar">
    <div class="sidebar-top">
      <button class="icon-btn" type="button" title="隐藏侧边栏" @click="emit('toggle')">
        <el-icon :size="18"><Fold /></el-icon>
      </button>
      <div class="brand-row">
        <img class="brand-logo" src="/logo.svg" alt="法律顾问" width="32" height="32" />
        <div>
          <div class="brand">法律顾问</div>
          <div class="user">{{ displayName }}</div>
        </div>
      </div>
    </div>

    <button class="new-chat-btn" type="button" @click="emit('newChat')">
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
        @click="emit('select', item.id)"
      >
        <span class="session-title">{{ item.title }}</span>
        <button
          class="delete-btn"
          type="button"
          title="删除"
          @click="emit('delete', item.id, $event)"
        >
          <el-icon><Delete /></el-icon>
        </button>
      </div>
      <div v-if="!sessions.length" class="empty">暂无历史，发送第一条消息后会出现在这里</div>
    </div>

    <div class="sidebar-footer">
      <button v-if="isAdmin" class="footer-btn" type="button" @click="emit('workbench')">
        LLM 工作台
      </button>
      <button class="footer-btn" type="button" @click="emit('lawLibrary')">法律文献</button>
      <button v-if="isAdmin" class="footer-btn" type="button" @click="emit('users')">
        人员管理
      </button>
      <button class="footer-btn ghost" type="button" @click="emit('logout')">退出登录</button>
    </div>
  </aside>
</template>

<style scoped>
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

@media (max-width: 860px) {
  .sidebar {
    border-right: 0;
    border-bottom: 1px solid #e5e7eb;
    height: auto;
    max-height: 40vh;
  }
}
</style>
