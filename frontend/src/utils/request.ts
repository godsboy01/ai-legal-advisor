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

request.interceptors.response.use(
  (response: AxiosResponse<ApiResult>) => {
    const payload = response.data
    if (payload && typeof payload.code === 'number' && payload.code !== 0) {
      if (payload.code === 401) {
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
    if (status === 401) {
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
