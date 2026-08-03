/**
 * 材料上传 API（Iter-4）。
 * multipart 走 FormData；下载用 blob。
 */
import request, { getData, type ApiResult } from '@/utils/request'

export interface UserFile {
  id: number
  sessionId?: number | null
  originalName: string
  contentType: string
  sizeBytes: number
  createdAt?: string
}

export function fetchFiles(sessionId?: number) {
  return getData(
    request.get<ApiResult<UserFile[]>>('/api/v1/files', {
      params: sessionId != null ? { sessionId } : undefined,
    }),
  )
}

export function uploadFile(file: File, sessionId?: number) {
  const form = new FormData()
  form.append('file', file)
  if (sessionId != null) {
    form.append('sessionId', String(sessionId))
  }
  return getData(
    request.post<ApiResult<UserFile>>('/api/v1/files', form, {
      timeout: 120_000,
    }),
  )
}

export function deleteFile(fileId: number) {
  return getData(request.delete<ApiResult<null>>(`/api/v1/files/${fileId}`))
}

/** 带鉴权下载并触发浏览器保存 */
export async function downloadFile(file: UserFile) {
  const response = await request.get<Blob>(`/api/v1/files/${file.id}/content`, {
    responseType: 'blob',
    timeout: 120_000,
  })
  const blob = response.data
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = file.originalName || `file-${file.id}`
  a.click()
  URL.revokeObjectURL(url)
}

export function formatFileSize(bytes?: number) {
  if (bytes == null || bytes < 0) return '-'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}
