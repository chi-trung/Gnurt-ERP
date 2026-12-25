import { extractApiErrorMessage, http } from '@/api/http'
import { toast } from '@/stores/toastStore'

/**
 * Downloads a real Apache POI `.xlsx` workbook from `/api/v1/reporting/exports/*`.
 * Ref: issue #33
 */
export async function downloadExcelExport(
  apiPath: string,
  fallbackFileName: string,
  isVi: boolean,
): Promise<void> {
  try {
    const response = await http.get<Blob>(apiPath, { responseType: 'blob' })
    const disposition = String(response.headers['content-disposition'] ?? '')
    const match = disposition.match(/filename="?([^";]+)"?/i)
    const fileName = match?.[1] ?? fallbackFileName
    const blob = new Blob([response.data], {
      type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    })
    const url = URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = fileName
    document.body.appendChild(anchor)
    anchor.click()
    anchor.remove()
    URL.revokeObjectURL(url)
    toast.success(
      isVi ? 'Đã xuất tệp Excel' : 'Excel exported',
      fileName,
    )
  } catch (err) {
    const parsed = extractApiErrorMessage(err)
    toast.error(
      isVi ? 'Không thể xuất tệp Excel' : 'Excel export failed',
      parsed.message,
    )
  }
}
