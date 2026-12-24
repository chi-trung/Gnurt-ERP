import type { ReactNode } from 'react'
import { X } from 'lucide-react'
import { useLocaleStore } from '@/stores/localeStore'
import { cn } from '@/lib/utils'

export const MAX_BULK_SELECTION = 50

interface BulkActionBarProps {
  selectedCount: number
  /** Optional breakdown such as "3 eligible for Approve, 1 skipped". */
  breakdownText?: string
  maxSelection?: number
  onClear: () => void
  actions: ReactNode
  className?: string
}

/**
 * Sticky contextual toolbar rendered above DataTable whenever rows are selected.
 * Ref: docs/05-frontend-spec.md#4
 */
export function BulkActionBar({
  selectedCount,
  breakdownText,
  maxSelection = MAX_BULK_SELECTION,
  onClear,
  actions,
  className,
}: BulkActionBarProps) {
  const locale = useLocaleStore((s) => s.locale)
  if (selectedCount === 0) return null

  const exceedsCap = selectedCount > maxSelection

  return (
    <div
      className={cn(
        'flex flex-wrap items-center justify-between gap-3 rounded-[4px] border border-brand/30 bg-brand-subtle px-3 py-2',
        className,
      )}
    >
      <div className="flex min-w-0 flex-wrap items-center gap-2 text-[12px]">
        <span className="font-semibold tabular-nums text-brand">
          {locale === 'vi' ? `Đã chọn ${selectedCount}` : `${selectedCount} selected`}
        </span>
        {breakdownText && (
          <span className="text-ink-secondary">— {breakdownText}</span>
        )}
        {exceedsCap && (
          <span className="font-medium text-status-danger">
            {locale === 'vi'
              ? `(Tối đa ${maxSelection} mục mỗi lượt)`
              : `(Max ${maxSelection} items per batch)`}
          </span>
        )}
      </div>

      <div className="flex flex-wrap items-center gap-1.5">
        {actions}
        <button
          type="button"
          onClick={onClear}
          className="ml-1 inline-flex h-[26px] items-center gap-1 rounded-[3px] px-2 text-[11px] font-medium text-ink-secondary hover:bg-surface hover:text-ink"
        >
          <X className="h-3 w-3" strokeWidth={1.8} />
          {locale === 'vi' ? 'Bỏ chọn' : 'Clear'}
        </button>
      </div>
    </div>
  )
}
