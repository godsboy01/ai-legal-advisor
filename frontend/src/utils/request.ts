/**
 * 统一 Axios 实例：注入 Bearer Token，处理业务码 / 401 / 429。
 * 登录注册的 401 不清会话；其它 401 会登出并跳转登录页。流式咨询不走这里，见 api/chat.ts。
 */
import axios, {
  type AxiosInstance,
  type AxiosResponse,
  type InternalAxiosRequestConfig,
} from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'

/** 与后端 Result 对齐的统一响应结构 */
export interface ApiResult<T = unknown> {
  code: number
  message: string
  data: T
}

const USER_STORAGE_KEY = 'ai-legal-advisor-user'

const request: AxiosInstance = axios.create({
  baseURL: '/',
  timeout: 15000,
})

function readPersistedToken(): string {
  try {
    const raw = localStorage.getItem(USER_STORAGE_KEY)
    if (!raw) {
      return ''
    }
    const parsed = JSON.parse(raw) as { token?: string }
    return parsed.token || ''
  } catch {
    return ''
  }
}

request.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = readPersistedToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

function isAuthAttempt(url?: string): boolean {
  if (!url) {
    return false
  }
  return url.includes('/api/v1/auth/login') || url.includes('/api/v1/auth/register')
}

request.interceptors.response.use(
  (response: AxiosResponse<ApiResult>) => {
    const payload = response.data
    if (payload && typeof payload.code === 'number' && payload.code !== 0) {
      // 【学习】登录/注册失败的 401 不要清会话；否则输错密码也会被踢去登录页
      if (payload.code === 401 && !isAuthAttempt(response.config.url)) {
        void handleUnauthorized()
      } else {
        ElMessage.error(payload.message || '请求失败')
      }
      return Promise.reject(payload)
    }
    return response
  },
  (error) => {
    const status = error.response?.status
    const message =
      error.response?.data?.message || error.message || '网络异常，请稍后重试'
    if (status === 401 && !isAuthAttempt(error.config?.url)) {
      void handleUnauthorized()
    } else if (status === 429) {
      ElMessage.warning(message || '请求过于频繁，请稍后再试')
    } else {
      ElMessage.error(message)
    }
    return Promise.reject(error)
  },
)

async function handleUnauthorized() {
  // 【学习】动态 import，避免 request.ts 与 user store 循环依赖
  const { useUserStore } = await import('@/stores/user')
  const userStore = useUserStore()
  if (userStore.token) {
    userStore.logout()
    ElMessage.warning('登录已失效，请重新登录')
  }
  if (router.currentRoute.value.path !== '/login') {
    await router.push({
      path: '/login',
      query: { redirect: router.currentRoute.value.fullPath },
    })
  }
}

export default request

/** 取出业务 data；失败时抛出 */
export async function getData<T>(promise: Promise<AxiosResponse<ApiResult<T>>>): Promise<T> {
  const { data } = await promise
  return data.data
}
