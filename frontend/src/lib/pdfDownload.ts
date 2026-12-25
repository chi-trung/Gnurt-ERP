import { extractApiErrorMessage, http } from '@/api/http'
import { toast } from '@/stores/toastStore'

/**
 * Streams a real PDF from the backend (`GET .../{id}/pdf`) and triggers browser download.
 * Ref: docs/04-api-conventions.md §3
 */
export async function downloadDocumentPdf(
  apiPath: string,
  fallbackFileName: string,
  isVi: boolean,
): Promise<void> {
  try {
    const response = await http.get<Blob>(apiPath, { responseType: 'blob' })
    const disposition = String(response.headers['content-disposition'] ?? '')
    const match = disposition.match(/filename="?([^";]+)"?/i)
    const fileName = match?.[1] ?? fallbackFileName
    const blob = new Blob([response.data], { type: 'application/pdf' })
    const url = URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = fileName
    document.body.appendChild(anchor)
    anchor.click()
    anchor.remove()
    URL.revokeObjectURL(url)
    toast.success(
      isVi ? 'Đã tải tệp PDF' : 'PDF downloaded',
      fileName,
    )
  } catch (err) {
    const parsed = extractApiErrorMessage(err)
    toast.error(
      isVi ? 'Không thể tải tệp PDF' : 'Failed to download PDF',
      parsed.message,
    )
  }
}
