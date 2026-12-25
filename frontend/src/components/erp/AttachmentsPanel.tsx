import { useRef, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Download, FileText, Paperclip, Upload } from 'lucide-react'
import { filesApi } from '@/api/filesApi'
import { extractApiErrorMessage } from '@/api/http'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { toast } from '@/stores/toastStore'

interface AttachmentsPanelProps {
  entityType: string
  entityId: string
}

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

export function AttachmentsPanel({ entityType, entityId }: AttachmentsPanelProps) {
  const tr = useTr()
  const queryClient = useQueryClient()
  const fileRef = useRef<HTMLInputElement>(null)
  const [uploading, setUploading] = useState(false)

  const query = useQuery({
    queryKey: ['files', entityType, entityId],
    queryFn: () => filesApi.list(entityType, entityId),
    enabled: Boolean(entityId) && entityId !== 'new',
    retry: false,
  })

  const handleFileChange = async (file: File | undefined) => {
    if (!file) return
    setUploading(true)
    try {
      await filesApi.upload(file, entityType, entityId)
      toast.success(tr('Đã tải tệp đính kèm', 'Attachment uploaded'), file.name)
      await queryClient.invalidateQueries({ queryKey: ['files', entityType, entityId] })
    } catch (err) {
      toast.error(tr('Tải tệp thất bại', 'Upload failed'), extractApiErrorMessage(err).message)
    } finally {
      setUploading(false)
      if (fileRef.current) fileRef.current.value = ''
    }
  }

  const files = query.data ?? []

  return (
    <div className="space-y-2.5">
      <div className="flex items-center justify-between gap-2">
        <span className="inline-flex items-center gap-1.5 text-[12px] font-medium text-ink">
          <Paperclip className="h-3.5 w-3.5 text-ink-muted" strokeWidth={1.7} />
          {tr(`Tài liệu đính kèm (${files.length})`, `Attachments (${files.length})`)}
        </span>
        <div>
          <input
            ref={fileRef}
            type="file"
            accept=".pdf,.png,.jpg,.jpeg,.xlsx,.xls"
            className="hidden"
            onChange={(e) => void handleFileChange(e.target.files?.[0])}
          />
          <Button
            size="xs"
            variant="secondary"
            loading={uploading}
            onClick={() => fileRef.current?.click()}
          >
            <Upload className="h-3 w-3" strokeWidth={1.7} />
            {tr('Tải lên', 'Upload')}
          </Button>
        </div>
      </div>

      {files.length === 0 ? (
        <div className="rounded-[4px] border border-dashed border-border-strong bg-surface-muted/40 px-4 py-5 text-center text-[12px] text-ink-muted">
          {tr(
            'Chưa có tệp nào. Hỗ trợ PDF, PNG, JPG, Excel (tối đa 10 MB).',
            'No attachments yet. Supports PDF, PNG, JPG, Excel (max 10 MB).',
          )}
        </div>
      ) : (
        <div className="divide-y divide-border overflow-hidden rounded-[4px] border border-border bg-surface">
          {files.map((item) => (
            <div
              key={item.id}
              className="flex items-center justify-between gap-3 px-3 py-2 hover:bg-surface-muted/50"
            >
              <div className="flex min-w-0 items-center gap-2">
                <FileText className="h-4 w-4 shrink-0 text-brand" strokeWidth={1.7} />
                <div className="min-w-0">
                  <div className="truncate text-[12.5px] font-medium text-ink">
                    {item.fileName}
                  </div>
                  <div className="text-[11px] tabular-nums text-ink-muted">
                    {formatBytes(item.sizeBytes)}
                  </div>
                </div>
              </div>
              <Button
                size="xs"
                variant="ghost"
                onClick={() => void filesApi.download(item.id, item.fileName)}
              >
                <Download className="h-3.5 w-3.5" strokeWidth={1.7} />
                {tr('Tải xuống', 'Download')}
              </Button>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
