import { cn } from '@/lib/utils'

export type DocumentStatus =
  | 'DRAFT'
  | 'PENDING_APPROVAL'
  | 'SENT'
  | 'APPROVED'
  | 'ACCEPTED'
  | 'CONFIRMED'
  | 'POSTED'
  | 'OPEN'
  | 'ACTIVE'
  | 'PARTIALLY_RECEIVED'
  | 'PARTIALLY_DELIVERED'
  | 'PARTIALLY_PAID'
  | 'RECEIVED'
  | 'DELIVERED'
  | 'PAID'
  | 'COMPLETED'
  | 'CONVERTED_TO_SO'
  | 'CONVERTED_TO_PO'
  | 'CLOSED'
  | 'REJECTED'
  | 'CANCELLED'
  | 'EXPIRED'
  | 'LOCKED'
  | 'INACTIVE'
  | 'OVERDUE'

interface StatusMeta {
  label: string
  dotClass: string
}

const STATUS_MAP: Record<string, StatusMeta> = {
  DRAFT: { label: 'Draft', dotClass: 'bg-status-draft' },
  PENDING_APPROVAL: { label: 'Pending Approval', dotClass: 'bg-status-info' },
  SENT: { label: 'Sent', dotClass: 'bg-status-info' },
  APPROVED: { label: 'Approved', dotClass: 'bg-status-success' },
  ACCEPTED: { label: 'Accepted', dotClass: 'bg-status-success' },
  CONFIRMED: { label: 'Confirmed', dotClass: 'bg-status-success' },
  POSTED: { label: 'Posted', dotClass: 'bg-status-success' },
  OPEN: { label: 'Open', dotClass: 'bg-status-success' },
  ACTIVE: { label: 'Active', dotClass: 'bg-status-success' },
  PARTIALLY_RECEIVED: { label: 'Partially Received', dotClass: 'bg-status-warning' },
  PARTIALLY_DELIVERED: { label: 'Partially Delivered', dotClass: 'bg-status-warning' },
  PARTIALLY_PAID: { label: 'Partially Paid', dotClass: 'bg-status-warning' },
  RECEIVED: { label: 'Received', dotClass: 'bg-status-closed' },
  DELIVERED: { label: 'Delivered', dotClass: 'bg-status-closed' },
  PAID: { label: 'Paid', dotClass: 'bg-status-closed' },
  COMPLETED: { label: 'Completed', dotClass: 'bg-status-closed' },
  CONVERTED_TO_SO: { label: 'Converted to SO', dotClass: 'bg-status-closed' },
  CONVERTED_TO_PO: { label: 'Converted to PO', dotClass: 'bg-status-closed' },
  CLOSED: { label: 'Closed', dotClass: 'bg-status-closed' },
  REJECTED: { label: 'Rejected', dotClass: 'bg-status-danger' },
  CANCELLED: { label: 'Cancelled', dotClass: 'bg-status-danger' },
  EXPIRED: { label: 'Expired', dotClass: 'bg-status-danger' },
  LOCKED: { label: 'Locked', dotClass: 'bg-status-danger' },
  INACTIVE: { label: 'Inactive', dotClass: 'bg-status-draft' },
  OVERDUE: { label: 'Overdue', dotClass: 'bg-status-danger' },
}

interface StatusIndicatorProps {
  status: DocumentStatus | string
  /** "inline" = 6px dot + plain dark text (tables). "header" = flat bordered rectangular tag. */
  variant?: 'inline' | 'header'
  className?: string
}

/**
 * Mature enterprise status indicator — intentionally avoids pastel pill badges.
 * Ref: docs/05-frontend-spec.md#1
 */
export function StatusIndicator({
  status,
  variant = 'inline',
  className,
}: StatusIndicatorProps) {
  const normalized = status.toUpperCase()
  const meta = STATUS_MAP[normalized] ?? {
    label: status.replace(/_/g, ' '),
    dotClass: 'bg-status-draft',
  }

  if (variant === 'header') {
    return (
      <span
        className={cn(
          'inline-flex items-center gap-1.5 whitespace-nowrap rounded-[2px] border border-border-strong bg-surface px-2 py-0.5 text-[11px] font-medium uppercase tracking-wide text-ink',
          className,
        )}
      >
        <span className={cn('h-1.5 w-1.5 shrink-0 rounded-[1px]', meta.dotClass)} />
        {meta.label}
      </span>
    )
  }

  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 whitespace-nowrap text-[12px] text-ink',
        className,
      )}
    >
      <span className={cn('h-1.5 w-1.5 shrink-0 rounded-[1px]', meta.dotClass)} />
      <span>{meta.label}</span>
    </span>
  )
}
