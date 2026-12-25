import { useEffect, useState, type ReactNode } from 'react'
import { AlertTriangle, Info, X } from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { useLocaleStore } from '@/stores/localeStore'
import { cn } from '@/lib/utils'

export interface ConfirmActionPayload {
  reason?: string
}

interface ConfirmActionDialogProps {
  open: boolean
  title: string
  impactSummary: ReactNode
  confirmLabel?: string
  cancelLabel?: string
  tone?: 'primary' | 'danger'
  reasonRequired?: boolean
  reasonOptional?: boolean
  reasonLabel?: string
  reasonPlaceholder?: string
  minReasonLength?: number
  /** Forces user to type this exact code (e.g. "2026-12" when closing a fiscal period). */
  typedConfirmValue?: string
  loading?: boolean
  onCancel: () => void
  onConfirm: (payload: ConfirmActionPayload) => void | Promise<void>
}

/**
 * Mandatory confirmation dialog for destructive or state-finalizing ERP actions.
 * Ref: docs/05-frontend-spec.md#3
 */
export function ConfirmActionDialog({
  open,
  title,
  impactSummary,
  confirmLabel,
  cancelLabel,
  tone = 'primary',
  reasonRequired = false,
  reasonOptional = false,
  reasonLabel,
  reasonPlaceholder,
  minReasonLength = 5,
  typedConfirmValue,
  loading = false,
  onCancel,
  onConfirm,
}: ConfirmActionDialogProps) {
  const locale = useLocaleStore((s) => s.locale)
  const [reason, setReason] = useState('')
  const [typed, setTyped] = useState('')

  const resolvedConfirm = confirmLabel ?? (locale === 'vi' ? 'Xác nhận' : 'Confirm')
  const resolvedCancel = cancelLabel ?? (locale === 'vi' ? 'Hủy' : 'Cancel')
  const resolvedReasonLabel = reasonLabel ?? (locale === 'vi' ? 'Lý do' : 'Reason')
  const resolvedReasonPlaceholder =
    reasonPlaceholder ??
    (locale === 'vi'
      ? 'Nhập lý do lưu nhật ký (tối thiểu 5 ký tự)...'
      : 'Enter reason for audit log (min 5 characters)...')

  useEffect(() => {
    if (open) {
      setReason('')
      setTyped('')
    }
  }, [open])

  if (!open) return null

  const showReason = reasonRequired || reasonOptional
  const reasonValid = !reasonRequired || reason.trim().length >= minReasonLength
  const typedValid = !typedConfirmValue || typed.trim() === typedConfirmValue
  const canSubmit = reasonValid && typedValid && !loading

  const handleConfirm = async () => {
    if (!canSubmit) return
    await onConfirm({
      reason: showReason ? reason.trim() || undefined : undefined,
    })
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-ink/40 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="confirm-dialog-title"
      onClick={() => {
        if (!loading) onCancel()
      }}
    >
      <div
        className="w-full max-w-[460px] rounded-[6px] border border-border-strong bg-surface shadow-[0_8px_24px_rgba(15,23,42,0.12)]"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="flex items-start justify-between gap-3 border-b border-border px-4 py-3">
          <div className="flex min-w-0 items-center gap-2">
            {tone === 'danger' ? (
              <AlertTriangle className="h-4 w-4 shrink-0 text-status-danger" strokeWidth={1.8} />
            ) : (
              <Info className="h-4 w-4 shrink-0 text-brand" strokeWidth={1.8} />
            )}
            <h2
              id="confirm-dialog-title"
              className="truncate text-[14px] font-semibold text-ink"
            >
              {title}
            </h2>
          </div>
          <button
            type="button"
            disabled={loading}
            onClick={onCancel}
            className="rounded-[2px] p-0.5 text-ink-muted hover:bg-surface-muted hover:text-ink disabled:opacity-40"
            aria-label={locale === 'vi' ? 'Đóng hộp thoại' : 'Close dialog'}
          >
            <X className="h-4 w-4" strokeWidth={1.7} />
          </button>
        </div>

        {/* Body */}
        <div className="space-y-3 px-4 py-4">
          <div
            className={cn(
              'rounded-[3px] border px-3 py-2.5 text-[12.5px] leading-relaxed text-ink',
              tone === 'danger'
                ? 'border-status-danger/30 bg-[#fef2f2]'
                : 'border-border bg-canvas',
            )}
          >
            {impactSummary}
          </div>

          {showReason && (
            <div className="space-y-1">
              <label className="block text-[12px] font-medium text-ink">
                {resolvedReasonLabel}
                {reasonRequired && <span className="ml-0.5 text-status-danger">*</span>}
              </label>
              <textarea
                rows={3}
                value={reason}
                disabled={loading}
                onChange={(e) => setReason(e.target.value)}
                placeholder={resolvedReasonPlaceholder}
                className="w-full resize-none rounded-[3px] border border-border-strong bg-surface px-2.5 py-2 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none focus:ring-1 focus:ring-brand/30"
              />
              {reasonRequired && reason.length > 0 && !reasonValid && (
                <p className="text-[11px] text-status-danger">
                  {locale === 'vi'
                    ? `Vui lòng nhập tối thiểu ${minReasonLength} ký tự.`
                    : `Please enter at least ${minReasonLength} characters.`}
                </p>
              )}
            </div>
          )}

          {typedConfirmValue && (
            <div className="space-y-1">
              <label className="block text-[12px] font-medium text-ink">
                {locale === 'vi' ? 'Nhập ' : 'Type '}
                <code className="rounded-[2px] border border-border bg-canvas px-1 font-mono text-[11px] font-semibold">
                  {typedConfirmValue}
                </code>
                {locale === 'vi' ? ' để xác nhận' : ' to confirm'}
              </label>
              <input
                type="text"
                value={typed}
                disabled={loading}
                onChange={(e) => setTyped(e.target.value)}
                placeholder={typedConfirmValue}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 font-mono text-[12px] text-ink focus:border-brand focus:outline-none focus:ring-1 focus:ring-brand/30"
              />
            </div>
          )}
        </div>

        {/* Footer */}
        <div className="flex items-center justify-end gap-2 border-t border-border bg-canvas/60 px-4 py-2.5">
          <Button variant="secondary" disabled={loading} onClick={onCancel}>
            {resolvedCancel}
          </Button>
          <Button
            variant={tone === 'danger' ? 'danger' : 'primary'}
            loading={loading}
            disabled={!canSubmit}
            onClick={handleConfirm}
          >
            {resolvedConfirm}
          </Button>
        </div>
      </div>
    </div>
  )
}
