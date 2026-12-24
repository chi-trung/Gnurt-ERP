import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus, RotateCcw, Search } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { purchasingApi, type SupplierBillDto } from '@/api/purchasingApi'
import {
  ConfirmActionDialog,
  CurrencyText,
  DataTable,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

export function SupplierBillsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [targetBill, setTargetBill] = useState<SupplierBillDto | null>(null)

  const query = useQuery({
    queryKey: ['purchasing', 'bills', { page, size, search }],
    queryFn: () => purchasingApi.listBills({ page, size, search: search.trim() || undefined }),
    retry: false,
  })

  const postMutation = useMutation({
    mutationFn: (id: string) => purchasingApi.postBill(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'bills'] })
      setTargetBill(null)
    },
  })

  const columns = useMemo<ColumnDef<SupplierBillDto>[]>(
    () => [
      {
        accessorKey: 'billNo',
        header: 'Bill No.',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.billNo}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'supplierName',
        header: 'Supplier',
        cell: ({ row }) => (
          <span className="block max-w-[240px] truncate font-medium text-ink">
            {row.original.supplierName}
          </span>
        ),
        meta: { minWidth: 200 },
      },
      {
        accessorKey: 'poNo',
        header: 'PO Ref',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.poNo ?? '—'}
          </span>
        ),
        meta: { minWidth: 120 },
      },
      {
        accessorKey: 'dueDate',
        header: 'Due Date',
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.dueDate}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'totalAmount',
        header: 'Total (VND)',
        cell: ({ row }) => <CurrencyText value={row.original.totalAmount} />,
        meta: { minWidth: 130, align: 'right' },
      },
      {
        accessorKey: 'paidAmount',
        header: 'Paid (VND)',
        cell: ({ row }) => <CurrencyText value={row.original.paidAmount} />,
        meta: { minWidth: 130, align: 'right' },
      },
      {
        accessorKey: 'status',
        header: 'Status',
        cell: ({ row }) => <StatusIndicator status={row.original.status} />,
        meta: { minWidth: 135 },
      },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 90, align: 'right' },
        cell: ({ row }) =>
          row.original.status === 'DRAFT' ? (
            <PermissionGate permission="purchasing:bill:post">
              <Button size="xs" variant="primary" onClick={() => setTargetBill(row.original)}>
                Post
              </Button>
            </PermissionGate>
          ) : null,
      },
    ],
    [],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Hóa đơn nhà cung cấp', 'Supplier Bills')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Khi ghi sổ sẽ ghi nhận thuế giá trị gia tăng đầu vào và công nợ phải trả nhà cung cấp.',
              'Posting clears GRNI, records Input VAT, and books Accounts Payable.',
            )}
          </p>
        </div>

        <PermissionGate permission="purchasing:bill:write">
          <Button variant="primary">
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo hóa đơn mới', 'New Bill')}
          </Button>
        </PermissionGate>
      </div>

      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <div className="relative min-w-[200px] flex-1 sm:max-w-[300px]">
          <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted" strokeWidth={1.7} />
          <input
            type="text"
            value={search}
            onChange={(e) => { setSearch(e.target.value); setPage(0) }}
            placeholder="Search bill number or supplier..."
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
          />
        </div>
        {search && (
          <Button size="sm" variant="ghost" onClick={() => { setSearch(''); setPage(0) }}>
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            Reset
          </Button>
        )}
      </div>

      <DataTable
        data={query.data?.items ?? []}
        columns={columns}
        loading={query.isLoading}
        error={
          parsedError
            ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() }
            : null
        }
        emptyTitle={tr('Chưa có hóa đơn nhà cung cấp nào.', 'No supplier bills found.')}
        pagination={{
          page,
          size,
          totalElements: query.data?.totalElements ?? 0,
          totalPages: query.data?.totalPages ?? 1,
          onPageChange: setPage,
          onPageSizeChange: (s) => { setSize(s); setPage(0) },
        }}
      />

      <ConfirmActionDialog
        open={Boolean(targetBill)}
        title={`Post Supplier Bill ${targetBill?.billNo}?`}
        impactSummary="Posts balanced double-entry Journal Entry (DR 2020 GRNI + DR 1310 Input VAT / CR 2010 AP). Once posted, this bill cannot be edited or deleted."
        confirmLabel="Post Bill"
        tone="primary"
        loading={postMutation.isPending}
        onCancel={() => setTargetBill(null)}
        onConfirm={() => {
          if (targetBill) postMutation.mutate(targetBill.id)
        }}
      />
    </div>
  )
}
