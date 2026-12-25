import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Download, Printer } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { salesApi, type DeliveryOrderDto } from '@/api/salesApi'
import {
  BulkActionBar,
  ConfirmActionDialog,
  DataTable,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { translateEnum } from '@/i18n/messages'
import { useTr } from '@/i18n/useTr'
import { exportRowsToCsv } from '@/lib/csvExport'
import { downloadDocumentPdf } from '@/lib/pdfDownload'
import { toast } from '@/stores/toastStore'
import { useLocaleStore } from '@/stores/localeStore'

export function DeliveryOrdersPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [target, setTarget] = useState<DeliveryOrderDto | null>(null)
  const [printNotice, setPrintNotice] = useState(false)

  const query = useQuery({
    queryKey: ['sales', 'deliveries', { page, size }],
    queryFn: () => salesApi.listDeliveries({ page, size }),
    retry: false,
  })

  const confirmMutation = useMutation({
    mutationFn: (id: string) => salesApi.confirmDelivery(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['sales'] })
      queryClient.invalidateQueries({ queryKey: ['inventory'] })
      toast.success(
        tr('Đã xác nhận xuất kho', 'Delivery confirmed'),
        target?.doNo,
      )
      setTarget(null)
    },
    onError: (err) => {
      const parsed = extractApiErrorMessage(err)
      toast.error(tr('Xác nhận thất bại', 'Confirmation failed'), parsed.message)
    },
  })

  const columns = useMemo<ColumnDef<DeliveryOrderDto>[]>(
    () => [
      {
        id: 'select',
        header: ({ table }) => (
          <input type="checkbox" checked={table.getIsAllPageRowsSelected()} onChange={table.getToggleAllPageRowsSelectedHandler()} aria-label={tr('Chọn tất cả', 'Select all deliveries')} className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand" />
        ),
        cell: ({ row }) => (
          <input type="checkbox" checked={row.getIsSelected()} onChange={row.getToggleSelectedHandler()} aria-label={row.original.doNo} className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand" />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      { accessorKey: 'doNo', header: tr('Số phiếu xuất', 'Delivery No.'), cell: ({ row }) => <span className="text-[12.5px] font-medium text-brand">{row.original.doNo}</span>, meta: { minWidth: 130 } },
      { accessorKey: 'soNo', header: tr('Mã đơn bán', 'Sales Order'), cell: ({ row }) => <span className="text-[12px] text-ink-secondary">{row.original.soNo}</span>, meta: { minWidth: 120 } },
      { accessorKey: 'customerName', header: tr('Khách hàng', 'Customer'), cell: ({ row }) => <span className="block max-w-[240px] truncate text-ink">{row.original.customerName}</span>, meta: { minWidth: 200 } },
      { accessorKey: 'warehouseCode', header: tr('Kho xuất', 'Warehouse'), cell: ({ row }) => <span className="text-[12px] text-ink-secondary">{row.original.warehouseCode}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'deliveryDate', header: tr('Ngày giao', 'Date'), cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.deliveryDate}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'status', header: tr('Trạng thái', 'Status'), cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 120 } },
      {
        id: 'actions',
        header: tr('Thao tác', 'Actions'),
        enableSorting: false,
        meta: { minWidth: 155, align: 'right' },
        cell: ({ row }) => (
          <div className="flex items-center justify-end gap-1.5">
            <Button
              size="xs"
              variant="ghost"
              onClick={() =>
                downloadDocumentPdf(
                  `/inventory/dos/${row.original.id}/pdf`,
                  `${row.original.doNo}.pdf`,
                  locale === 'vi',
                )
              }
              title={tr('Tải PDF phiếu xuất', 'Download PDF')}
            >
              <Printer className="h-3 w-3" strokeWidth={1.7} />
              PDF
            </Button>
            {row.original.status === 'DRAFT' ? (
              <PermissionGate permission="inventory:do:confirm">
                <Button size="xs" variant="primary" onClick={() => setTarget(row.original)}>
                  {tr('Xác nhận', 'Confirm')}
                </Button>
              </PermissionGate>
            ) : null}
          </div>
        ),
      },
    ],
    [tr, locale],
  )

  const items = query.data?.items ?? []
  const selectedRows = items.filter((r) => Boolean(rowSelection[r.id]))
  const selectedCount = selectedRows.length
  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  const handleExportCsv = () => {
    const rowsToExport = selectedRows.length > 0 ? selectedRows : items
    if (rowsToExport.length === 0) return
    exportRowsToCsv(`delivery-orders-${dayjs().format('YYYYMMDD-HHmm')}.csv`, rowsToExport, [
      { header: tr('Số phiếu xuất', 'Delivery No.'), value: (r) => r.doNo },
      { header: tr('Mã đơn bán', 'Sales Order'), value: (r) => r.soNo },
      { header: tr('Khách hàng', 'Customer'), value: (r) => r.customerName },
      { header: tr('Kho xuất', 'Warehouse'), value: (r) => r.warehouseCode },
      { header: tr('Ngày giao', 'Delivery Date'), value: (r) => r.deliveryDate },
      { header: tr('Trạng thái', 'Status'), value: (r) => translateEnum(r.status, locale) },
    ])
  }

  const handlePrint = () => {
    const targets = selectedRows.length > 0 ? selectedRows : items.slice(0, 1)
    if (targets.length === 0) return
    void Promise.all(
      targets.map((d) =>
        downloadDocumentPdf(
          `/inventory/dos/${d.id}/pdf`,
          `${d.doNo}.pdf`,
          locale === 'vi',
        ),
      ),
    )
  }

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Phiếu xuất kho', 'Delivery Orders')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Khi xác nhận sẽ trừ tồn kho thực tế, giải phóng hàng giữ chỗ và tự ghi nhận giá vốn hàng bán.',
              'Confirming deducts on-hand & reserved stock and posts cost of goods sold.',
            )}
          </p>
        </div>
        <div className="flex items-center gap-2 print:hidden">
          <Button size="sm" variant="secondary" disabled={items.length === 0} onClick={handlePrint}>
            <Printer className="h-3.5 w-3.5" strokeWidth={1.7} />
            {tr('In PDF', 'Print PDF')}
          </Button>
          <Button size="sm" variant="secondary" disabled={items.length === 0} onClick={handleExportCsv}>
            <Download className="h-3.5 w-3.5" strokeWidth={1.7} />
            {tr('Xuất Excel', 'Export')}
          </Button>
        </div>
      </div>

      {printNotice && (
        <div className="flex items-center justify-between rounded-[3px] border border-border bg-surface-muted px-3 py-2 text-[12px] text-ink-secondary print:hidden">
          <span>
            {tr(
              'Đang dùng chế độ in của trình duyệt (Chọn "Lưu dưới dạng PDF"). Xuất PDF từ máy chủ sẽ được bổ sung sau.',
              'Using browser print dialog (choose "Save as PDF"). Server-side PDF export is coming soon.',
            )}
          </span>
          <button
            type="button"
            onClick={() => setPrintNotice(false)}
            className="ml-3 text-[11px] font-medium text-brand hover:underline"
          >
            {tr('Ẩn', 'Dismiss')}
          </button>
        </div>
      )}

      <BulkActionBar
        selectedCount={selectedCount}
        onClear={() => setRowSelection({})}
        actions={
          <>
            <Button size="xs" variant="secondary" onClick={handlePrint}>
              <Printer className="h-3 w-3" strokeWidth={1.7} />
              {tr('In PDF', 'Print PDF')}
            </Button>
            <Button size="xs" variant="secondary" onClick={handleExportCsv}>
              <Download className="h-3 w-3" strokeWidth={1.7} />
              {tr('Xuất Excel', 'Export')}
            </Button>
          </>
        }
      />

      <DataTable
        data={items}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle={tr('Chưa có phiếu xuất kho nào.', 'No delivery orders found.')}
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: (p) => { setPage(p); setRowSelection({}) }, onPageSizeChange: (s) => { setSize(s); setPage(0); setRowSelection({}) } }}
      />

      <ConfirmActionDialog
        open={Boolean(target)}
        title={tr(`Xác nhận xuất kho ${target?.doNo}?`, `Confirm Delivery Order ${target?.doNo}?`)}
        impactSummary={tr(
          'Trừ tồn kho thực tế và hàng giữ chỗ, ghi thẻ kho bất biến và hạch toán giá vốn hàng bán.',
          'Deducts on-hand & reserved stock, appends immutable ledger movement, and posts COGS.',
        )}
        confirmLabel={tr('Xác nhận xuất kho', 'Confirm Delivery')}
        tone="primary"
        loading={confirmMutation.isPending}
        onCancel={() => setTarget(null)}
        onConfirm={() => {
          if (target) confirmMutation.mutate(target.id)
        }}
      />
    </div>
  )
}
