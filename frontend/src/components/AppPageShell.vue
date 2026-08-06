<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'

defineProps<{
  title: string
  subtitle?: string
}>()

const router = useRouter()
const userStore = useUserStore()

const goChat = () => {
  void router.push('/')
}

const handleLogout = async () => {
  userStore.logout()
  await router.push('/login')
}
</script>

<template>
  <div class="shell">
    <header class="topbar">
      <div class="left">
        <el-button class="back-btn" @click="goChat">
          <el-icon class="back-icon"><ArrowLeft /></el-icon>
          返回咨询
        </el-button>
        <div class="divider" />
        <div class="brand-block" @click="goChat">
          <img class="brand-logo" src="/logo.svg" alt="法律顾问" width="28" height="28" />
          <div>
            <div class="brand">法律顾问</div>
            <div class="page-title">{{ title }}</div>
          </div>
        </div>
      </div>
      <div class="right">
        <span class="user">{{ userStore.displayName || '用户' }}</span>
        <el-button @click="goChat">法律咨询</el-button>
        <el-button @click="handleLogout">退出登录</el-button>
      </div>
    </header>
    <p v-if="subtitle" class="subtitle">{{ subtitle }}</p>
    <main class="body">
      <slot />
    </main>
  </div>
</template>

<style scoped>
.shell {
  min-height: 100vh;
  background: #f3f5f8;
}

.topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 24px;
  background: #1f2a37;
  color: #e8eef7;
}

.left,
.right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.back-btn {
  background: rgba(255, 255, 255, 0.1);
  border: 0;
  color: #fff;
}

.back-btn:hover {
  background: rgba(255, 255, 255, 0.18);
  color: #fff;
}

.back-icon {
  margin-right: 4px;
}

.divider {
  width: 1px;
  height: 28px;
  background: rgba(255, 255, 255, 0.2);
}

.brand-block {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
}

.brand-logo {
  flex-shrink: 0;
  border-radius: 6px;
}

.brand {
  font-size: 12px;
  opacity: 0.75;
}

.page-title {
  margin-top: 2px;
  font-size: 18px;
  font-weight: 650;
}

.user {
  font-size: 13px;
  opacity: 0.85;
}

.subtitle {
  margin: 0;
  padding: 12px 24px 0;
  color: #667085;
  font-size: 13px;
}

.body {
  max-width: 960px;
  margin: 0 auto;
  padding: 20px 20px 48px;
}

@media (max-width: 720px) {
  .topbar {
    flex-direction: column;
    align-items: stretch;
  }

  .right {
    justify-content: flex-end;
    flex-wrap: wrap;
  }
}
</style>
