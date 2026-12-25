import { useLocaleStore } from '@/stores/localeStore'
import { cn } from '@/lib/utils'

export type DocumentStatus =
  | 'DRAFT'
  | 'PENDING'
  | 'PENDING_APPROVAL'
  | 'SUBMITTED'
  | 'SENT'
  | 'APPROVED'
  | 'ACCEPTED'
  | 'CONFIRMED'
  | 'POSTED'
  | 'ISSUED'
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
  | 'REVERSED'
  | 'VOID'
  | 'EXPIRED'
  | 'LOCKED'
  | 'INACTIVE'
  | 'OVERDUE'

interface StatusMeta {
  vi: string
  en: string
  dotClass: string
}

const STATUS_MAP: Record<string, StatusMeta> = {
  DRAFT: { vi: 'Nháp', en: 'Draft', dotClass: 'bg-status-draft' },
  PENDING: { vi: 'Chờ xử lý', en: 'Pending', dotClass: 'bg-status-info' },
  PENDING_APPROVAL: { vi: 'Chờ duyệt', en: 'Pending Approval', dotClass: 'bg-status-info' },
  SUBMITTED: { vi: 'Đã gửi duyệt', en: 'Submitted', dotClass: 'bg-status-info' },
  SENT: { vi: 'Đã gửi', en: 'Sent', dotClass: 'bg-status-info' },
  APPROVED: { vi: 'Đã duyệt', en: 'Approved', dotClass: 'bg-status-success' },
  ACCEPTED: { vi: 'Đã chấp nhận', en: 'Accepted', dotClass: 'bg-status-success' },
  CONFIRMED: { vi: 'Đã xác nhận', en: 'Confirmed', dotClass: 'bg-status-success' },
  POSTED: { vi: 'Đã ghi sổ', en: 'Posted', dotClass: 'bg-status-success' },
  ISSUED: { vi: 'Đã phát hành', en: 'Issued', dotClass: 'bg-status-success' },
  OPEN: { vi: 'Đang mở', en: 'Open', dotClass: 'bg-status-success' },
  ACTIVE: { vi: 'Đang hoạt động', en: 'Active', dotClass: 'bg-status-success' },
  PARTIALLY_RECEIVED: { vi: 'Nhận 1 phần', en: 'Partially Received', dotClass: 'bg-status-warning' },
  PARTIALLY_DELIVERED: { vi: 'Giao 1 phần', en: 'Partially Delivered', dotClass: 'bg-status-warning' },
  PARTIALLY_PAID: { vi: 'Trả 1 phần', en: 'Partially Paid', dotClass: 'bg-status-warning' },
  RECEIVED: { vi: 'Đã nhập đủ', en: 'Received', dotClass: 'bg-status-closed' },
  DELIVERED: { vi: 'Đã giao đủ', en: 'Delivered', dotClass: 'bg-status-closed' },
  PAID: { vi: 'Đã thanh toán', en: 'Paid', dotClass: 'bg-status-closed' },
  COMPLETED: { vi: 'Hoàn tất', en: 'Completed', dotClass: 'bg-status-closed' },
  CONVERTED_TO_SO: { vi: 'Đã chuyển đơn bán', en: 'Converted to SO', dotClass: 'bg-status-closed' },
  CONVERTED_TO_PO: { vi: 'Đã chuyển đơn mua', en: 'Converted to PO', dotClass: 'bg-status-closed' },
  CLOSED: { vi: 'Đã đóng', en: 'Closed', dotClass: 'bg-status-closed' },
  REJECTED: { vi: 'Từ chối', en: 'Rejected', dotClass: 'bg-status-danger' },
  CANCELLED: { vi: 'Đã hủy', en: 'Cancelled', dotClass: 'bg-status-danger' },
  REVERSED: { vi: 'Đã đảo bút toán', en: 'Reversed', dotClass: 'bg-status-danger' },
  VOID: { vi: 'Vô hiệu', en: 'Void', dotClass: 'bg-status-danger' },
  EXPIRED: { vi: 'Hết hạn', en: 'Expired', dotClass: 'bg-status-danger' },
  LOCKED: { vi: 'Đã khóa', en: 'Locked', dotClass: 'bg-status-danger' },
  INACTIVE: { vi: 'Ngừng hoạt động', en: 'Inactive', dotClass: 'bg-status-draft' },
  OVERDUE: { vi: 'Quá hạn', en: 'Overdue', dotClass: 'bg-status-danger' },
  MATCHED: { vi: 'Khớp hoàn toàn', en: 'Matched', dotClass: 'bg-status-success' },
  UNMATCHED: { vi: 'Chưa đối chiếu', en: 'Unmatched', dotClass: 'bg-status-draft' },
  QTY_VARIANCE: { vi: 'Lệch số lượng', en: 'Qty Variance', dotClass: 'bg-status-danger' },
  PRICE_VARIANCE: { vi: 'Lệch đơn giá', en: 'Price Variance', dotClass: 'bg-status-warning' },
  BOTH_VARIANCE: { vi: 'Lệch SL & giá', en: 'Qty & Price Variance', dotClass: 'bg-status-danger' },
  OVERRIDDEN: { vi: 'Đã duyệt ngoại lệ', en: 'Overridden', dotClass: 'bg-status-info' },
  SUGGESTED: { vi: 'Gợi ý khớp', en: 'Suggested', dotClass: 'bg-status-info' },
  RECONCILED: { vi: 'Đã đối chiếu', en: 'Reconciled', dotClass: 'bg-status-success' },
  IGNORED: { vi: 'Bỏ qua', en: 'Ignored', dotClass: 'bg-status-draft' },
  WARNING: { vi: 'Cảnh báo', en: 'Warning', dotClass: 'bg-status-warning' },
  EXCEEDED: { vi: 'Vượt ngân sách', en: 'Exceeded', dotClass: 'bg-status-danger' },
  OK: { vi: 'Trong hạn mức', en: 'Within Budget', dotClass: 'bg-status-success' },
}

interface StatusIndicatorProps {
  status: DocumentStatus | string
  variant?: 'inline' | 'header'
  className?: string
}

export function StatusIndicator({
  status,
  variant = 'inline',
  className,
}: StatusIndicatorProps) {
  const locale = useLocaleStore((s) => s.locale)
  const normalized = status.toUpperCase()
  const meta = STATUS_MAP[normalized]
  const label = meta ? meta[locale] : status.replace(/_/g, ' ')
  const dotClass = meta?.dotClass ?? 'bg-status-draft'

  if (variant === 'header') {
    return (
      <span
        className={cn(
          'inline-flex items-center gap-1.5 whitespace-nowrap rounded-[3px] border border-border-strong bg-surface px-2 py-0.5 text-[11px] font-medium uppercase tracking-wide text-ink',
          className,
        )}
      >
        <span className={cn('h-1.5 w-1.5 shrink-0 rounded-[1px]', dotClass)} />
        {label}
      </span>
    )
  }

  return (
    <span className={cn('inline-flex items-center gap-1.5 whitespace-nowrap text-[12.5px] text-ink', className)}>
      <span className={cn('h-1.5 w-1.5 shrink-0 rounded-[1px]', dotClass)} />
      <span>{label}</span>
    </span>
  )
}
