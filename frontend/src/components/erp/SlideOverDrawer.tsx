import { useEffect, type ReactNode } from 'react'
import { X } from 'lucide-react'
import { useLocaleStore } from '@/stores/localeStore'
import { cn } from '@/lib/utils'

interface SlideOverDrawerProps {
  open: boolean
  title: string
  subtitle?: string
  side?: 'left' | 'right'
  size?: 'sm' | 'md' | 'lg'
  onClose: () => void
  footer?: ReactNode
  children: ReactNode
}

const SIZE_CLASSES = {
  sm: 'max-w-[380px]',
  md: 'max-w-[520px]',
  lg: 'max-w-[680px]',
}

/**
 * Reusable slide-over panel for quick previews, filters, and create/edit forms
 * across all ERP modules without losing table scroll context.
 */
export function SlideOverDrawer({
  open,
  title,
  subtitle,
  side = 'right',
  size = 'md',
  onClose,
  footer,
  children,
}: SlideOverDrawerProps) {
  const locale = useLocaleStore((s) => s.locale)
  useEffect(() => {
    if (!open) return
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [open, onClose])

  if (!open) return null

  return (
    <div
      className={cn(
        'fixed inset-0 z-50 flex bg-ink/35 backdrop-blur-[1px] transition-opacity',
        side === 'right' ? 'justify-end' : 'justify-start',
      )}
      role="dialog"
      aria-modal="true"
      onClick={onClose}
    >
      <div
        className={cn(
          'flex h-full w-full flex-col bg-surface shadow-[0_12px_40px_rgba(15,23,42,0.18)]',
          SIZE_CLASSES[size],
          side === 'right' ? 'border-l border-border' : 'border-r border-border',
        )}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex shrink-0 items-start justify-between gap-3 border-b border-border px-5 py-4">
          <div className="min-w-0">
            <h2 className="truncate text-[15px] font-semibold text-ink">{title}</h2>
            {subtitle && (
              <p className="mt-0.5 truncate text-[12px] text-ink-muted">{subtitle}</p>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-[4px] p-1 text-ink-muted hover:bg-surface-muted hover:text-ink"
            aria-label={locale === 'vi' ? 'Đóng bảng' : 'Close panel'}
          >
            <X className="h-4 w-4" strokeWidth={1.8} />
          </button>
        </div>

        <div className="erp-scroll flex-1 overflow-y-auto px-5 py-4">{children}</div>

        {footer && (
          <div className="flex shrink-0 items-center justify-end gap-2 border-t border-border bg-surface-muted/70 px-5 py-3">
            {footer}
          </div>
        )}
      </div>
    </div>
  )
}
