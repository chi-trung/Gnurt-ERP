import { http } from './http'
import type { ApiResponse } from './types'

export interface AttachmentDto {
  id: string
  entityType: string
  entityId?: string | null
  fileName: string
  contentType: string
  sizeBytes: number
  createdAt: string
}

export const filesApi = {
  async list(entityType: string, entityId: string): Promise<AttachmentDto[]> {
    const { data } = await http.get<ApiResponse<AttachmentDto[]>>('/files', {
      params: { entityType, entityId },
    })
    return data.data
  },

  async upload(file: File, entityType: string, entityId: string): Promise<AttachmentDto> {
    const form = new FormData()
    form.append('file', file)
    form.append('entityType', entityType)
    form.append('entityId', entityId)
    const { data } = await http.post<ApiResponse<AttachmentDto>>('/files/upload', form, {
      headers: { 'Content-Type': 'multipart/form-data' },
    })
    return data.data
  },

  async download(id: string, fallbackName: string): Promise<void> {
    const response = await http.get<Blob>(`/files/${id}/download`, {
      responseType: 'blob',
    })
    const url = URL.createObjectURL(response.data)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = fallbackName
    document.body.appendChild(anchor)
    anchor.click()
    anchor.remove()
    URL.revokeObjectURL(url)
  },
}
