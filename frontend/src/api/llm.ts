/**
 * LLM 工作台 API：厂商预设、可选模型、配置 CRUD、连通性测试，以及当前用户的默认模型偏好。
 */
import request, { getData, type ApiResult } from '@/utils/request'

export interface LlmVendorPreset {
  code: string
  label: string
  defaultBaseUrl: string
  defaultModel: string
}

export interface LlmProvider {
  id: number
  code: string
  name: string
  vendor: string
  vendorLabel: string
  baseUrl: string
  apiKeyMasked: string
  model: string
  enabled: boolean
  isDefault: boolean
  sortOrder: number
  createdAt?: string
  updatedAt?: string
}

export interface LlmProviderOption {
  id: number | null
  name: string
  vendor: string
  vendorLabel: string
  model: string
  isDefault: boolean
  fallback?: boolean
}

export interface LlmProviderUpsertPayload {
  code: string
  name: string
  vendor: string
  baseUrl: string
  apiKey?: string
  model: string
  enabled?: boolean
  isDefault?: boolean
  sortOrder?: number
}

export function fetchLlmPresets() {
  return getData(request.get<ApiResult<LlmVendorPreset[]>>('/api/v1/llm/providers/presets'))
}

export function fetchLlmOptions() {
  return getData(request.get<ApiResult<LlmProviderOption[]>>('/api/v1/llm/providers/options'))
}

/** 【学习】服务端偏好优先于 localStorage；换浏览器也能回到上次选用的模型 */
export function fetchLlmPreference() {
  return getData(request.get<ApiResult<{ providerId: number | null }>>('/api/v1/llm/preference'))
}

export function saveLlmPreference(providerId: number) {
  return getData(
    request.put<ApiResult<{ providerId: number }>>('/api/v1/llm/preference', { providerId }),
  )
}

export function fetchLlmProviders() {
  return getData(request.get<ApiResult<LlmProvider[]>>('/api/v1/llm/providers'))
}

export function createLlmProvider(payload: LlmProviderUpsertPayload) {
  return getData(request.post<ApiResult<LlmProvider>>('/api/v1/llm/providers', payload))
}

export function updateLlmProvider(id: number, payload: LlmProviderUpsertPayload) {
  return getData(request.put<ApiResult<LlmProvider>>(`/api/v1/llm/providers/${id}`, payload))
}

export function deleteLlmProvider(id: number) {
  return getData(request.delete<ApiResult<null>>(`/api/v1/llm/providers/${id}`))
}

export function setDefaultLlmProvider(id: number) {
  return getData(request.post<ApiResult<LlmProvider>>(`/api/v1/llm/providers/${id}/default`))
}

export function testLlmProvider(payload: {
  providerId?: number
  baseUrl?: string
  apiKey?: string
  model?: string
}) {
  return getData(request.post<ApiResult<{ reply: string }>>('/api/v1/llm/providers/test', payload))
}
