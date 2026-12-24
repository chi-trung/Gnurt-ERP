import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { extractApiErrorMessage } from '@/api/http'
import { salesApi, type SalesReturnDto } from '@/api/salesApi'
import { ConfirmActionDialog, DataTable, PermissionGate, StatusIndicator } from '@/components/erp'
import { Button } from '@/components/ui/Button'

export function SalesReturnsPage() {
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [target, setTarget] = useState<SalesReturnDto | null>(null)

  const query = useQuery({
    queryKey: ['sales', 'returns', { page, size }],
    queryFn: () => salesApi.listReturns({ page, size }),
    retry: false,
  })

  const receiveMutation = useMutation({
    mutationFn: (id: string) => salesApi.receiveReturn(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['sales'] })
      queryClient.invalidateQueries({ queryKey: ['inventory'] })
      setTarget(null)
    },
  })

  const columns = useMemo<ColumnDef<SalesReturnDto>[]>(
    () => [
      { accessorKey: 'returnNo', header: 'Return No.', cell: ({ row }) => <span className="font-mono text-[12px] font-medium text-brand">{row.original.returnNo}</span>, meta: { minWidth: 130 } },
      { accessorKey: 'doNo', header: 'DO Ref', cell: ({ row }) => <span className="font-mono text-[11.5px] text-ink-secondary">{row.original.doNo}</span>, meta: { minWidth: 120 } },
      { accessorKey: 'customerName', header: 'Customer', cell: ({ row }) => <span className="block max-w-[220px] truncate text-ink">{row.original.customerName}</span>, meta: { minWidth: 180 } },
      { accessorKey: 'reason', header: 'Reason', cell: ({ row }) => <span className="block max-w-[240px] truncate text-ink-secondary">{row.original.reason}</span>, meta: { minWidth: 180 } },
      { accessorKey: 'returnDate', header: 'Date', cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.returnDate}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'status', header: 'Status', cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 130 } },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 100, align: 'right' },
        cell: ({ row }) =>
          row.original.status === 'APPROVED' ? (
            <PermissionGate permission="sales:return:approve">
              <Button size="xs" variant="primary" onClick={() => setTarget(row.original)}>Receive</Button>
            </PermissionGate>
          ) : null,
      },
    ],
    [],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="border-b border-border pb-3">
        <h1 className="text-[20px] font-semibold tracking-tight text-ink">Sales Returns</h1>
        <p className="mt-0.5 text-[13px] text-ink-secondary">
          Receiving returns restores stock at original DO unit cost and reverses COGS (DR 1200 / CR 5010).
        </p>
      </div>

      <DataTable
        data={query.data?.items ?? []}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle="No sales returns found. Connect Sales API (#29)."
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: setPage, onPageSizeChange: (s) => { setSize(s); setPage(0) } }}
      />

      <ConfirmActionDialog
        open={Boolean(target)}
        title={`Receive Sales Return ${target?.returnNo}?`}
        impactSummary="Restores returned quantity to warehouse on-hand stock at original DO unit cost and posts DR 1200 Inventory / CR 5010 COGS."
        confirmLabel="Confirm Receive"
        tone="primary"
        loading={receiveMutation.isPending}
        onCancel={() => setTarget(null)}
        onConfirm={() => {
          if (target) receiveMutation.mutate(target.id)
        }}
      />
    </div>
  )
}
