/**
 * 法律文献知识库 API。
 */
import request, { getData, type ApiResult } from '@/utils/request'
import { formatFileSize } from '@/api/file'

export { formatFileSize }

export interface LawCategory {
  code: string
  label: string
}

export interface LawChunk {
  id: number
  chunkIndex: number
  title: string
  source: string
  content: string
  articleNo?: string | null
  chapterPath?: string | null
  chunkKind?: string | null
}

export interface LawDocument {
  id: number
  title: string
  category: string
  categoryLabel: string
  originalName: string
  contentType: string
  sizeBytes: number
  chunkCount: number
  status: string
  errorMsg?: string | null
  createdAt?: string
  chunks?: LawChunk[]
}

export function fetchLawCategories() {
  return getData(request.get<ApiResult<LawCategory[]>>('/api/v1/knowledge/documents/categories'))
}

export function fetchLawDocuments(category?: string) {
  return getData(
    request.get<ApiResult<LawDocument[]>>('/api/v1/knowledge/documents', {
      params: category ? { category } : undefined,
    }),
  )
}

export function fetchLawDocumentDetail(id: number) {
  return getData(request.get<ApiResult<LawDocument>>(`/api/v1/knowledge/documents/${id}`))
}

export function uploadLawDocument(file: File, category: string, title?: string) {
  const form = new FormData()
  form.append('file', file)
  form.append('category', category)
  if (title?.trim()) {
    form.append('title', title.trim())
  }
  return getData(
    request.post<ApiResult<LawDocument>>('/api/v1/knowledge/documents', form, {
      timeout: 180_000,
    }),
  )
}

export function deleteLawDocument(id: number) {
  return getData(request.delete<ApiResult<null>>(`/api/v1/knowledge/documents/${id}`))
}

/** ADMIN：按法条策略重新切片 */
export function rechunkLawDocument(id: number) {
  return getData(
    request.post<ApiResult<LawDocument>>(`/api/v1/knowledge/documents/${id}/rechunk`, null, {
      timeout: 180_000,
    }),
  )
}
