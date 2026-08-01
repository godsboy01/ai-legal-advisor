<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { createUser, fetchUsers, type UserItem } from '@/api/user'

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

onMounted(() => {
  void loadUsers()
})
</script>

<template>
  <div class="page">
    <header class="header">
      <h1>AiLegalAdvisor</h1>
      <p>脚手架联调页：验证 axios 代理与统一响应</p>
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
