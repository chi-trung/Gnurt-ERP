import { useMemo, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Check, Download, GitBranch, Plus, Printer, RotateCcw, Search, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { downloadDocumentPdf } from '@/lib/pdfDownload'
import { useLocaleStore } from '@/stores/localeStore'
import { purchasingApi, type PurchaseOrderDto } from '@/api/purchasingApi'
import {
  BulkActionBar,
  ConfirmActionDialog,
  CurrencyText,
  DataTable,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

function escapeCsvCell(value: unknown): string {
  const str = value == null ? '' : String(value)
  if (/[",\r\n]/.test(str)) {
    return `"${str.replace(/"/g, '""')}"`
  }
  return str
}

function downloadPurchaseOrdersCsv(rows: PurchaseOrderDto[], tr: (vi: string, en: string) => string) {
  const headers = [
    tr('Số đơn mua', 'PO No.'),
    tr('Nhà cung cấp', 'Supplier'),
    tr('Kho nhận', 'Warehouse'),
    tr('Ngày đặt', 'Order Date'),
    tr('Ngày giao dự kiến', 'Expected Date'),
    tr('Tạm tính', 'Subtotal'),
    tr('Chiết khấu', 'Discount'),
    tr('Thuế GTGT', 'VAT'),
    tr('Tổng cộng (VND)', 'Total (VND)'),
    tr('Trạng thái', 'Status'),
  ]
  const csvLines = [
    headers.map(escapeCsvCell).join(','),
    ...rows.map((row) =>
      [
        row.poNo,
        row.supplierName,
        row.warehouseCode,
        row.orderDate,
        row.expectedDate,
        row.subtotal,
        row.discountAmount,
        row.taxAmount,
        row.totalAmount,
        row.status,
      ]
        .map(escapeCsvCell)
        .join(','),
    ),
  ]
  const blob = new Blob([`\uFEFF${csvLines.join('\r\n')}`], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `purchase-orders-${dayjs().format('YYYY-MM-DD')}.csv`
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}

export function PurchaseOrdersPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [bulkMode, setBulkMode] = useState<'approve' | 'reject' | null>(null)

  const query = useQuery({
    queryKey: ['purchasing', 'orders', { page, size, search, status }],
    queryFn: () =>
      purchasingApi.listOrders({
        page,
        size,
        search: search.trim() || undefined,
        status: status || undefined,
      }),
    retry: false,
  })

  const items = query.data?.items ?? []
  const selectedRows = items.filter((r) => Boolean(rowSelection[r.id]))
  const eligibleRows = selectedRows.filter((r) => r.status === 'PENDING_APPROVAL')
  const skippedCount = selectedRows.length - eligibleRows.length

  const bulkMutation = useMutation({
    mutationFn: async ({ mode, reason }: { mode: 'approve' | 'reject'; reason?: string }) => {
      await Promise.allSettled(
        eligibleRows.map((po) =>
          mode === 'approve'
            ? purchasingApi.approveOrder(po.id, reason)
            : purchasingApi.rejectOrder(po.id, reason ?? ''),
        ),
      )
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'orders'] })
      setRowSelection({})
      setBulkMode(null)
    },
  })

  const columns = useMemo<ColumnDef<PurchaseOrderDto>[]>(
    () => [
      {
        id: 'select',
        header: ({ table }) => (
          <input
            type="checkbox"
            checked={table.getIsAllPageRowsSelected()}
            onChange={table.getToggleAllPageRowsSelectedHandler()}
            aria-label={tr('Chọn tất cả đơn đặt mua', 'Select all purchase orders')}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        cell: ({ row }) => (
          <input
            type="checkbox"
            checked={row.getIsSelected()}
            onChange={row.getToggleSelectedHandler()}
            aria-label={tr(`Chọn ${row.original.poNo}`, `Select ${row.original.poNo}`)}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      {
        accessorKey: 'poNo',
        header: 'PO No.',
        cell: ({ row }) => (
          <Link
            to={`/purchasing/orders/${row.original.id}`}
            className="font-mono text-[12px] font-medium text-brand hover:underline"
          >
            {row.original.poNo}
          </Link>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'supplierName',
        header: 'Supplier',
        cell: ({ row }) => (
          <span
            className="block max-w-[240px] truncate font-medium text-ink"
            title={row.original.supplierName}
          >
            {row.original.supplierName}
          </span>
        ),
        meta: { minWidth: 200 },
      },
      {
        accessorKey: 'warehouseCode',
        header: 'Warehouse',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.warehouseCode}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'orderDate',
        header: 'Order Date',
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.orderDate}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'totalAmount',
        header: 'Total (VND)',
        cell: ({ row }) => <CurrencyText value={row.original.totalAmount} />,
        meta: { minWidth: 140, align: 'right' },
      },
      {
        accessorKey: 'status',
        header: 'Status',
        cell: ({ row }) => <StatusIndicator status={row.original.status} />,
        meta: { minWidth: 160 },
      },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 150, align: 'right' },
        cell: ({ row }) => (
          <div className="flex items-center justify-end gap-1">
            <Button
              size="xs"
              variant="ghost"
              title={tr('Tải PDF đơn mua', 'Download PO PDF')}
              onClick={() =>
                void downloadDocumentPdf(
                  `/purchasing/orders/${row.original.id}/pdf`,
                  `${row.original.poNo}.pdf`,
                  locale === 'vi',
                )
              }
            >
              <Printer className="h-3.5 w-3.5" strokeWidth={1.7} />
              PDF
            </Button>
            <Button
              size="xs"
              variant="ghost"
              title={tr('Truy vết chứng từ', 'Trace document lineage')}
              onClick={() =>
                navigate(`/reporting/traceability?entityType=PO&entityId=${row.original.id}`)
              }
            >
              <GitBranch className="h-3.5 w-3.5" strokeWidth={1.7} />
              {tr('Truy vết', 'Trace')}
            </Button>
          </div>
        ),
      },
    ],
    [tr, locale, navigate],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Đơn đặt mua hàng', 'Purchase Orders')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Theo dõi phê duyệt, nhập kho từng phần và hóa đơn nhà cung cấp.',
              'Formal supplier orders tracking approval, partial receipts, and billing.',
            )}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button
            variant="secondary"
            disabled={items.length === 0}
            onClick={() => downloadPurchaseOrdersCsv(items, tr)}
          >
            <Download className="h-3.5 w-3.5" strokeWidth={1.7} />
            {tr('Xuất Excel', 'Export Excel')}
          </Button>
          <PermissionGate permission="purchasing:po:write">
            <Button variant="primary" onClick={() => navigate('/purchasing/orders/new')}>
              <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
              {tr('Tạo đơn mua mới', 'New PO')}
            </Button>
          </PermissionGate>
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <div className="relative min-w-[200px] flex-1 sm:max-w-[300px]">
          <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted" strokeWidth={1.7} />
          <input
            type="text"
            value={search}
            onChange={(e) => { setSearch(e.target.value); setPage(0) }}
            placeholder={tr('Tìm số đơn mua hoặc nhà cung cấp...', 'Search PO number or supplier...')}
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
          />
        </div>
        <select
          value={status}
          onChange={(e) => { setStatus(e.target.value); setPage(0) }}
          aria-label={tr('Lọc theo trạng thái', 'Filter by status')}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
        >
          <option value="">{tr('Tất cả trạng thái', 'All statuses')}</option>
          <option value="DRAFT">{tr('Nháp', 'Draft')}</option>
          <option value="PENDING_APPROVAL">{tr('Chờ duyệt', 'Pending Approval')}</option>
          <option value="APPROVED">{tr('Đã duyệt', 'Approved')}</option>
          <option value="PARTIALLY_RECEIVED">{tr('Nhận 1 phần', 'Partially Received')}</option>
          <option value="RECEIVED">{tr('Đã nhập đủ', 'Received')}</option>
          <option value="CANCELLED">{tr('Đã hủy', 'Cancelled')}</option>
        </select>
        {(search || status) && (
          <Button size="sm" variant="ghost" onClick={() => { setSearch(''); setStatus(''); setPage(0) }}>
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            {tr('Đặt lại', 'Reset')}
          </Button>
        )}
      </div>

      <BulkActionBar
        selectedCount={selectedRows.length}
        breakdownText={tr(
          `${eligibleRows.length} hợp lệ để duyệt/từ chối${skippedCount > 0 ? `, ${skippedCount} bỏ qua` : ''}`,
          `${eligibleRows.length} eligible for Approve/Reject${skippedCount > 0 ? `, ${skippedCount} skipped` : ''}`,
        )}
        onClear={() => setRowSelection({})}
        actions={
          <PermissionGate permission="purchasing:po:approve">
            <Button size="xs" variant="primary" disabled={eligibleRows.length === 0} onClick={() => setBulkMode('approve')}>
              <Check className="h-3 w-3" strokeWidth={1.8} />
              {tr(`Duyệt hàng loạt (${eligibleRows.length})`, `Bulk Approve (${eligibleRows.length})`)}
            </Button>
            <Button size="xs" variant="dangerOutline" disabled={eligibleRows.length === 0} onClick={() => setBulkMode('reject')}>
              <X className="h-3 w-3" strokeWidth={1.8} />
              {tr(`Từ chối hàng loạt (${eligibleRows.length})`, `Bulk Reject (${eligibleRows.length})`)}
            </Button>
          </PermissionGate>
        }
      />

      <DataTable
        data={items}
        columns={columns}
        loading={query.isLoading}
        error={
          parsedError
            ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() }
            : null
        }
        emptyTitle={tr('Chưa có đơn đặt mua hàng nào.', 'No purchase orders found.')}
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{
          page,
          size,
          totalElements: query.data?.totalElements ?? 0,
          totalPages: query.data?.totalPages ?? 1,
          onPageChange: (p) => { setPage(p); setRowSelection({}) },
          onPageSizeChange: (s) => { setSize(s); setPage(0); setRowSelection({}) },
        }}
      />

      <ConfirmActionDialog
        open={bulkMode !== null}
        title={
          bulkMode === 'approve'
            ? tr(`Phê duyệt ${eligibleRows.length} đơn đặt mua?`, `Approve ${eligibleRows.length} PO(s)?`)
            : tr(`Từ chối ${eligibleRows.length} đơn đặt mua?`, `Reject ${eligibleRows.length} PO(s)?`)
        }
        impactSummary={
          bulkMode === 'approve'
            ? tr(
                'Đơn đặt mua đã duyệt sẽ được phép lập phiếu nhập kho và hóa đơn nhà cung cấp.',
                'Approved POs are authorized for warehouse goods receipt (GRN) and supplier billing.',
              )
            : tr(
                'Đơn đặt mua bị từ chối sẽ chuyển về trạng thái Từ chối kèm lý do lưu trong nhật ký.',
                'Rejected POs return to Rejected status with your reason recorded in the audit log.',
              )
        }
        confirmLabel={
          bulkMode === 'approve'
            ? tr(`Phê duyệt ${eligibleRows.length}`, `Approve ${eligibleRows.length}`)
            : tr(`Từ chối ${eligibleRows.length}`, `Reject ${eligibleRows.length}`)
        }
        tone={bulkMode === 'reject' ? 'danger' : 'primary'}
        reasonRequired={bulkMode === 'reject'}
        reasonOptional={bulkMode === 'approve'}
        loading={bulkMutation.isPending}
        onCancel={() => setBulkMode(null)}
        onConfirm={({ reason }) => {
          if (!bulkMode) return
          bulkMutation.mutate({ mode: bulkMode, reason })
        }}
      />
    </div>
  )
}
