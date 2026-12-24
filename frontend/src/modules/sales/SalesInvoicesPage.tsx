import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import { Download, Printer } from 'lucide-react'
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

export function SalesInvoicesPage() {
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [target, setTarget] = useState<SalesInvoiceDto | null>(null)

  const query = useQuery({
    queryKey: ['sales', 'invoices', { page, size }],
    queryFn: () => salesApi.listInvoices({ page, size }),
    retry: false,
  })

  const postMutation = useMutation({
    mutationFn: (id: string) => salesApi.postInvoice(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['sales', 'invoices'] })
      setTarget(null)
    },
  })

  const columns = useMemo<ColumnDef<SalesInvoiceDto>[]>(
    () => [
      {
        id: 'select',
        header: ({ table }) => (
          <input type="checkbox" checked={table.getIsAllPageRowsSelected()} onChange={table.getToggleAllPageRowsSelectedHandler()} aria-label="Select all invoices" className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand" />
        ),
        cell: ({ row }) => (
          <input type="checkbox" checked={row.getIsSelected()} onChange={row.getToggleSelectedHandler()} aria-label={`Select ${row.original.invoiceNo}`} className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand" />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      { accessorKey: 'invoiceNo', header: 'Invoice No.', cell: ({ row }) => <span className="font-mono text-[12px] font-medium text-brand">{row.original.invoiceNo}</span>, meta: { minWidth: 130 } },
      { accessorKey: 'customerName', header: 'Customer', cell: ({ row }) => <span className="block max-w-[240px] truncate text-ink">{row.original.customerName}</span>, meta: { minWidth: 200 } },
      { accessorKey: 'dueDate', header: 'Due Date', cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.dueDate}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'totalAmount', header: 'Total (VND)', cell: ({ row }) => <CurrencyText value={row.original.totalAmount} />, meta: { minWidth: 130, align: 'right' } },
      { accessorKey: 'paidAmount', header: 'Paid (VND)', cell: ({ row }) => <CurrencyText value={row.original.paidAmount} />, meta: { minWidth: 130, align: 'right' } },
      { accessorKey: 'status', header: 'Status', cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 135 } },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 90, align: 'right' },
        cell: ({ row }) =>
          row.original.status === 'DRAFT' ? (
            <PermissionGate permission="sales:invoice:post">
              <Button size="xs" variant="primary" onClick={() => setTarget(row.original)}>Post</Button>
            </PermissionGate>
          ) : null,
      },
    ],
    [],
  )

  const selectedCount = Object.values(rowSelection).filter(Boolean).length
  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="border-b border-border pb-3">
        <h1 className="text-[20px] font-semibold tracking-tight text-ink">Sales Invoices (AR)</h1>
        <p className="mt-0.5 text-[13px] text-ink-secondary">
          Posting books DR 1100 Accounts Receivable / CR 4010 Revenue + CR 2110 Output VAT.
        </p>
      </div>

      <BulkActionBar
        selectedCount={selectedCount}
        onClear={() => setRowSelection({})}
        actions={
          <>
            <Button size="xs" variant="secondary"><Printer className="h-3 w-3" strokeWidth={1.7} />Print PDF</Button>
            <Button size="xs" variant="secondary"><Download className="h-3 w-3" strokeWidth={1.7} />Export</Button>
          </>
        }
      />

      <DataTable
        data={query.data?.items ?? []}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle="No sales invoices found. Connect Sales API (#29)."
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: (p) => { setPage(p); setRowSelection({}) }, onPageSizeChange: (s) => { setSize(s); setPage(0); setRowSelection({}) } }}
      />

      <ConfirmActionDialog
        open={Boolean(target)}
        title={`Post Sales Invoice ${target?.invoiceNo}?`}
        impactSummary="Posts balanced double-entry Journal Entry (DR 1100 AR / CR 4010 Revenue + CR 2110 Output VAT). Cannot be edited once posted."
        confirmLabel="Post Invoice"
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
