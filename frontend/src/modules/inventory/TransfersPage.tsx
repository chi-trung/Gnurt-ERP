import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { inventoryApi, type StockTransferDto } from '@/api/inventoryApi'
import {
  ConfirmActionDialog,
  DataTable,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

export function TransfersPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [target, setTarget] = useState<StockTransferDto | null>(null)

  const query = useQuery({
    queryKey: ['inventory', 'transfers', { page, size }],
    queryFn: () => inventoryApi.listTransfers({ page, size }),
    retry: false,
  })

  const completeMutation = useMutation({
    mutationFn: (id: string) => inventoryApi.completeTransfer(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['inventory'] })
      setTarget(null)
    },
  })

  const columns = useMemo<ColumnDef<StockTransferDto>[]>(
    () => [
      {
        accessorKey: 'transferNo',
        header: 'Transfer No.',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.transferNo}
          </span>
        ),
        meta: { minWidth: 135 },
      },
      {
        accessorKey: 'fromWarehouseCode',
        header: 'From',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.fromWarehouseCode}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'toWarehouseCode',
        header: 'To',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.toWarehouseCode}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'transferDate',
        header: 'Date',
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.transferDate}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'status',
        header: 'Status',
        cell: ({ row }) => <StatusIndicator status={row.original.status} />,
        meta: { minWidth: 120 },
      },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 100, align: 'right' },
        cell: ({ row }) =>
          row.original.status === 'DRAFT' ? (
            <PermissionGate permission="inventory:transfer:write">
              <Button size="xs" variant="primary" onClick={() => setTarget(row.original)}>
                Complete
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
            {tr('Chuyển kho nội bộ', 'Stock Transfers')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr('Luân chuyển hàng hóa giữa các kho theo đúng giá vốn bình quân kho xuất.', 'Move stock between warehouses at source Moving Average Cost.')}
          </p>
        </div>

        <PermissionGate permission="inventory:transfer:write">
          <Button variant="primary">
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo phiếu chuyển kho', 'New Transfer')}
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
        emptyTitle={tr('Chưa có phiếu chuyển kho nào.', 'No transfers found.')}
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
        title={`Complete Transfer ${target?.transferNo}?`}
        impactSummary={`Moves stock from ${target?.fromWarehouseCode} to ${target?.toWarehouseCode} and updates both warehouse ledgers atomically.`}
        confirmLabel="Complete Transfer"
        tone="primary"
        loading={completeMutation.isPending}
        onCancel={() => setTarget(null)}
        onConfirm={() => {
          if (target) completeMutation.mutate(target.id)
        }}
      />
    </div>
  )
}
