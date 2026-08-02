import request, { getData, type ApiResult } from '@/utils/request'

export interface UserProfile {
  id: number
  username: string
  nickname?: string | null
  status?: number
  role?: string
  createdAt?: string
  updatedAt?: string
}

export interface LoginPayload {
  username: string
  password: string
}

export interface RegisterPayload {
  username: string
  password: string
  nickname?: string
}

export interface LoginResult {
  token: string
  tokenType: string
  user: UserProfile
}

export function login(payload: LoginPayload) {
  return getData(request.post<ApiResult<LoginResult>>('/api/v1/auth/login', payload))
}

export function register(payload: RegisterPayload) {
  return getData(request.post<ApiResult<UserProfile>>('/api/v1/auth/register', payload))
}

export function fetchCurrentUser() {
  return getData(request.get<ApiResult<UserProfile>>('/api/v1/auth/me'))
}
