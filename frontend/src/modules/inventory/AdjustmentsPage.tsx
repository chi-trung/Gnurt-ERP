import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { inventoryApi, type StockAdjustmentDto } from '@/api/inventoryApi'
import {
  ConfirmActionDialog,
  DataTable,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

export function AdjustmentsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [target, setTarget] = useState<{
    row: StockAdjustmentDto
    mode: 'approve' | 'reject'
  } | null>(null)

  const query = useQuery({
    queryKey: ['inventory', 'adjustments', { page, size }],
    queryFn: () => inventoryApi.listAdjustments({ page, size }),
    retry: false,
  })

  const mutation = useMutation({
    mutationFn: async ({
      id,
      mode,
      reason,
    }: {
      id: string
      mode: 'approve' | 'reject'
      reason?: string
    }) =>
      mode === 'approve'
        ? inventoryApi.approveAdjustment(id, reason)
        : inventoryApi.rejectAdjustment(id, reason ?? ''),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['inventory'] })
      setTarget(null)
    },
  })

  const columns = useMemo<ColumnDef<StockAdjustmentDto>[]>(
    () => [
      {
        accessorKey: 'adjustmentNo',
        header: 'Adjustment No.',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.adjustmentNo}
          </span>
        ),
        meta: { minWidth: 140 },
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
        accessorKey: 'adjustmentDate',
        header: 'Date',
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.adjustmentDate}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'reason',
        header: 'Reason',
        cell: ({ row }) => (
          <span className="block max-w-[260px] truncate text-ink" title={row.original.reason}>
            {row.original.reason}
          </span>
        ),
        meta: { minWidth: 200 },
      },
      {
        accessorKey: 'status',
        header: 'Status',
        cell: ({ row }) => <StatusIndicator status={row.original.status} />,
        meta: { minWidth: 140 },
      },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 140, align: 'right' },
        cell: ({ row }) =>
          row.original.status === 'PENDING_APPROVAL' ? (
            <PermissionGate permission="inventory:adjustment:approve">
              <div className="flex items-center justify-end gap-1">
                <Button
                  size="xs"
                  variant="dangerOutline"
                  onClick={() => setTarget({ row: row.original, mode: 'reject' })}
                >
                  Reject
                </Button>
                <Button
                  size="xs"
                  variant="primary"
                  onClick={() => setTarget({ row: row.original, mode: 'approve' })}
                >
                  Approve
                </Button>
              </div>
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
            {tr('Kiểm kê & điều chỉnh kho', 'Stock Adjustments')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr('Đối chiếu số lượng thực tế với hệ thống và tự động hạch toán chênh lệch thừa/thiếu.', 'Reconcile physical counts and post variance gain/loss entries.')}
          </p>
        </div>

        <PermissionGate permission="inventory:adjustment:write">
          <Button variant="primary">
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo phiếu điều chỉnh', 'New Adjustment')}
          </Button>
        </PermissionGate>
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
        emptyTitle={tr('Chưa có phiếu điều chỉnh nào.', 'No adjustments found.')}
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
        open={Boolean(target)}
        title={
          target?.mode === 'approve'
            ? `Approve Adjustment ${target.row.adjustmentNo}?`
            : `Reject Adjustment ${target?.row.adjustmentNo}?`
        }
        impactSummary={
          target?.mode === 'approve'
            ? 'Posts immutable stock variance adjustments and gain/loss Journal Entry.'
            : 'Adjustment returns to Rejected state with your reason logged.'
        }
        confirmLabel={target?.mode === 'approve' ? 'Approve' : 'Reject'}
        tone={target?.mode === 'reject' ? 'danger' : 'primary'}
        reasonRequired
        loading={mutation.isPending}
        onCancel={() => setTarget(null)}
        onConfirm={({ reason }) => {
          if (!target) return
          mutation.mutate({ id: target.row.id, mode: target.mode, reason })
        }}
      />
    </div>
  )
}
