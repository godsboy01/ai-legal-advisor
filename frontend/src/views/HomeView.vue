<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { createUser, fetchUsers, type UserItem } from '@/api/user'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()
const loading = ref(false)
const users = ref<UserItem[]>([])
const form = reactive({
  username: '',
  password: '',
  nickname: '',
})

const loadUsers = async () => {
  loading.value = true
  try {
    users.value = await fetchUsers()
  } finally {
    loading.value = false
  }
}

const handleCreate = async () => {
  if (!form.username || !form.password) {
    ElMessage.warning('请填写用户名和密码')
    return
  }
  await createUser({
    username: form.username,
    password: form.password,
    nickname: form.nickname || undefined,
  })
  ElMessage.success('创建成功')
  form.username = ''
  form.password = ''
  form.nickname = ''
  await loadUsers()
}

const handleLogout = async () => {
  userStore.logout()
  ElMessage.success('已退出登录')
  await router.push('/login')
}

onMounted(() => {
  void userStore.loadProfile().catch(() => undefined)
  void loadUsers()
})
</script>

<template>
  <div class="page">
    <header class="header">
      <div>
        <h1>AiLegalAdvisor</h1>
        <p>已登录：{{ userStore.displayName || '未知用户' }} · 可管理测试用户</p>
      </div>
      <el-button @click="handleLogout">退出登录</el-button>
    </header>

    <el-card class="card">
      <template #header>新建测试用户</template>
      <el-form label-width="80px" @submit.prevent>
        <el-form-item label="用户名">
          <el-input v-model="form.username" placeholder="username" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" show-password placeholder="password" />
        </el-form-item>
        <el-form-item label="昵称">
          <el-input v-model="form.nickname" placeholder="可选" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleCreate">创建</el-button>
          <el-button @click="loadUsers">刷新列表</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card class="card" v-loading="loading">
      <template #header>用户列表</template>
      <el-table :data="users" stripe empty-text="暂无数据">
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="username" label="用户名" />
        <el-table-column prop="nickname" label="昵称" />
        <el-table-column prop="role" label="角色" width="100" />
        <el-table-column prop="createdAt" label="创建时间" min-width="160" />
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.page {
  max-width: 960px;
  margin: 0 auto;
  padding: 32px 20px 48px;
}

.header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 24px;
}

.header h1 {
  margin: 0 0 8px;
  font-size: 28px;
}

.header p {
  margin: 0;
  color: #666;
}

.card {
  margin-bottom: 20px;
}
</style>
