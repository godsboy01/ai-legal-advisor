<script setup lang="ts">
/** 登录页：提交账号密码，成功后按 redirect 回到原页面。注册不在本页处理。 */
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const loading = ref(false)
const form = reactive({
  username: '',
  password: '',
})

const handleLogin = async () => {
  if (!form.username || !form.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    await userStore.login({
      username: form.username,
      password: form.password,
    })
    ElMessage.success('登录成功')
    // 【学习】redirect 可能是数组；只接受字符串，避免把非法 query 直接塞进路由
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    await router.replace(redirect)
  } catch {
    // 失败提示由 request 拦截器给出，避免登录页抛出未处理的 401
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
            <div class="title">登录账号</div>
          </div>
        </div>
      </template>
      <el-form label-width="72px" @submit.prevent>
        <el-form-item label="用户名">
          <el-input v-model="form.username" placeholder="请输入用户名" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            placeholder="请输入密码"
            @keyup.enter="handleLogin"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="handleLogin">登录</el-button>
          <el-button link type="primary" @click="router.push('/register')">去注册</el-button>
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
