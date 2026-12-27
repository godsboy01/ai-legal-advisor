<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()
const loading = ref(false)
const form = reactive({
  username: '',
  password: '',
  nickname: '',
})

const handleRegister = async () => {
  if (!form.username || !form.password) {
    ElMessage.warning('请填写用户名和密码')
    return
  }
  if (form.password.length < 6) {
    ElMessage.warning('密码至少 6 位')
    return
  }
  loading.value = true
  try {
    await userStore.register({
      username: form.username,
      password: form.password,
      nickname: form.nickname || undefined,
    })
    ElMessage.success('注册成功，请登录')
    await router.push('/login')
  } catch {
    // 失败提示由 request 拦截器给出
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-page">
    <el-card class="auth-card">
      <template #header>
        <div class="brand-head">
          <img src="/logo.svg" alt="法律顾问" width="36" height="36" />
          <div>
            <div class="product">法律顾问</div>
            <div class="title">注册账号</div>
          </div>
        </div>
      </template>
      <el-form label-width="72px" @submit.prevent>
        <el-form-item label="用户名">
          <el-input v-model="form.username" placeholder="3-64 位" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" show-password placeholder="至少 6 位" />
        </el-form-item>
        <el-form-item label="昵称">
          <el-input v-model="form.nickname" placeholder="可选" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="handleRegister">注册</el-button>
          <el-button link type="primary" @click="router.push('/login')">已有账号</el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 24px;
  background: linear-gradient(160deg, #eef3f8 0%, #f7f5f0 100%);
}

.auth-card {
  width: min(420px, 100%);
}

.brand-head {
  display: flex;
  align-items: center;
  gap: 12px;
}

.product {
  font-size: 13px;
  color: #667085;
}

.title {
  margin-top: 2px;
  font-size: 18px;
  font-weight: 600;
}
</style>
