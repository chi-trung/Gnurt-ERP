import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { useNavigate } from 'react-router-dom'
import { Download, GitBranch, Printer } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { salesApi, type SalesInvoiceDto } from '@/api/salesApi'
import {
  BulkActionBar,
  ConfirmActionDialog,
  CurrencyText,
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

export function SalesInvoicesPage() {
  const tr = useTr()
  const navigate = useNavigate()
  const locale = useLocaleStore((s) => s.locale)
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [target, setTarget] = useState<SalesInvoiceDto | null>(null)
  const [printNotice, setPrintNotice] = useState(false)

  const query = useQuery({
    queryKey: ['sales', 'invoices', { page, size }],
    queryFn: () => salesApi.listInvoices({ page, size }),
    retry: false,
  })

  const postMutation = useMutation({
    mutationFn: (id: string) => salesApi.postInvoice(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['sales', 'invoices'] })
      toast.success(
        tr('Đã ghi sổ hóa đơn', 'Invoice posted'),
        target?.invoiceNo,
      )
      setTarget(null)
    },
    onError: (err) => {
      const parsed = extractApiErrorMessage(err)
      toast.error(tr('Ghi sổ thất bại', 'Post failed'), parsed.message)
    },
  })

  const columns = useMemo<ColumnDef<SalesInvoiceDto>[]>(
    () => [
      {
        id: 'select',
        header: ({ table }) => (
          <input type="checkbox" checked={table.getIsAllPageRowsSelected()} onChange={table.getToggleAllPageRowsSelectedHandler()} aria-label={tr('Chọn tất cả', 'Select all invoices')} className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand" />
        ),
        cell: ({ row }) => (
          <input type="checkbox" checked={row.getIsSelected()} onChange={row.getToggleSelectedHandler()} aria-label={row.original.invoiceNo} className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand" />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      { accessorKey: 'invoiceNo', header: tr('Số hóa đơn', 'Invoice No.'), cell: ({ row }) => <span className="text-[12.5px] font-medium text-brand">{row.original.invoiceNo}</span>, meta: { minWidth: 130 } },
      { accessorKey: 'customerName', header: tr('Khách hàng', 'Customer'), cell: ({ row }) => <span className="block max-w-[240px] truncate text-ink">{row.original.customerName}</span>, meta: { minWidth: 200 } },
      { accessorKey: 'dueDate', header: tr('Hạn thanh toán', 'Due Date'), cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.dueDate}</span>, meta: { minWidth: 120 } },
      { accessorKey: 'totalAmount', header: tr('Tổng tiền (VND)', 'Total (VND)'), cell: ({ row }) => <CurrencyText value={row.original.totalAmount} />, meta: { minWidth: 135, align: 'right' } },
      { accessorKey: 'paidAmount', header: tr('Đã thu (VND)', 'Paid (VND)'), cell: ({ row }) => <CurrencyText value={row.original.paidAmount} />, meta: { minWidth: 135, align: 'right' } },
      { accessorKey: 'status', header: tr('Trạng thái', 'Status'), cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 135 } },
      {
        id: 'actions',
        header: tr('Thao tác', 'Actions'),
        enableSorting: false,
        meta: { minWidth: 210, align: 'right' },
        cell: ({ row }) => (
          <div className="flex items-center justify-end gap-1">
            <Button
              size="xs"
              variant="ghost"
              onClick={() =>
                navigate(`/reporting/traceability?entityType=INVOICE&entityId=${row.original.id}`)
              }
              title={tr('Truy vết chứng từ', 'Trace document lineage')}
            >
              <GitBranch className="h-3.5 w-3.5" strokeWidth={1.7} />
              {tr('Truy vết', 'Trace')}
            </Button>
            <Button
              size="xs"
              variant="ghost"
              onClick={() =>
                downloadDocumentPdf(
                  `/sales/invoices/${row.original.id}/pdf`,
                  `${row.original.invoiceNo}.pdf`,
                  locale === 'vi',
                )
              }
              title={tr('Tải PDF hóa đơn', 'Download PDF')}
            >
              <Printer className="h-3 w-3" strokeWidth={1.7} />
              PDF
            </Button>
            {row.original.status === 'DRAFT' ? (
              <PermissionGate permission="sales:invoice:post">
                <Button size="xs" variant="primary" onClick={() => setTarget(row.original)}>
                  {tr('Ghi sổ', 'Post')}
                </Button>
              </PermissionGate>
            ) : null}
          </div>
        ),
      },
    ],
    [tr, locale, navigate],
  )

  const items = query.data?.items ?? []
  const selectedRows = items.filter((r) => Boolean(rowSelection[r.id]))
  const selectedCount = selectedRows.length
  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  const handleExportCsv = () => {
    const rowsToExport = selectedRows.length > 0 ? selectedRows : items
    if (rowsToExport.length === 0) return
    exportRowsToCsv(`sales-invoices-${dayjs().format('YYYYMMDD-HHmm')}.csv`, rowsToExport, [
      { header: tr('Số hóa đơn', 'Invoice No.'), value: (r) => r.invoiceNo },
      { header: tr('Mã đơn bán', 'Sales Order'), value: (r) => r.soNo ?? '' },
      { header: tr('Khách hàng', 'Customer'), value: (r) => r.customerName },
      { header: tr('Hạn thanh toán', 'Due Date'), value: (r) => r.dueDate },
      { header: tr('Tổng tiền (VND)', 'Total (VND)'), value: (r) => r.totalAmount },
      { header: tr('Đã thu (VND)', 'Paid (VND)'), value: (r) => r.paidAmount },
      { header: tr('Trạng thái', 'Status'), value: (r) => translateEnum(r.status, locale) },
    ])
  }

  const handlePrint = () => {
    const targets = selectedRows.length > 0 ? selectedRows : items.slice(0, 1)
    if (targets.length === 0) return
    void Promise.all(
      targets.map((inv) =>
        downloadDocumentPdf(
          `/sales/invoices/${inv.id}/pdf`,
          `${inv.invoiceNo}.pdf`,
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
            {tr('Hóa đơn bán hàng', 'Sales Invoices')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Khi ghi sổ sẽ tự hạch toán công nợ phải thu, doanh thu bán hàng và thuế giá trị gia tăng đầu ra.',
              'Posting books accounts receivable, sales revenue, and output VAT.',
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
        emptyTitle={tr('Chưa có hóa đơn bán hàng nào.', 'No sales invoices found.')}
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: (p) => { setPage(p); setRowSelection({}) }, onPageSizeChange: (s) => { setSize(s); setPage(0); setRowSelection({}) } }}
      />

      <ConfirmActionDialog
        open={Boolean(target)}
        title={tr(`Ghi sổ hóa đơn ${target?.invoiceNo}?`, `Post Sales Invoice ${target?.invoiceNo}?`)}
        impactSummary={tr(
          'Ghi nhận bút toán cân bằng Nợ phải thu / Có doanh thu & thuế giá trị gia tăng đầu ra. Hóa đơn đã ghi sổ không thể chỉnh sửa.',
          'Posts balanced double-entry journal entry. Cannot be edited once posted.',
        )}
        confirmLabel={tr('Ghi sổ hóa đơn', 'Post Invoice')}
        tone="primary"
        loading={postMutation.isPending}
        onCancel={() => setTarget(null)}
        onConfirm={() => {
          if (target) postMutation.mutate(target.id)
        }}
      />
    </div>
  )
}
