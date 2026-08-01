import request, { getData, type ApiResult } from '@/utils/request'

export interface UserItem {
  id: number
  username: string
  nickname?: string | null
  createdAt?: string
  updatedAt?: string
}

export interface UserCreatePayload {
  username: string
  password: string
  nickname?: string
}

export function fetchUsers() {
  return getData(request.get<ApiResult<UserItem[]>>('/api/users'))
}

export function createUser(payload: UserCreatePayload) {
  return getData(request.post<ApiResult<UserItem>>('/api/users', payload))
}
