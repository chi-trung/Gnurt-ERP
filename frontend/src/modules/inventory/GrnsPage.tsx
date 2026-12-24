import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { inventoryApi, type GrnDto } from '@/api/inventoryApi'
import {
  ConfirmActionDialog,
  DataTable,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

export function GrnsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [target, setTarget] = useState<GrnDto | null>(null)

  const query = useQuery({
    queryKey: ['inventory', 'grns', { page, size }],
    queryFn: () => inventoryApi.listGrns({ page, size }),
    retry: false,
  })

  const confirmMutation = useMutation({
    mutationFn: (id: string) => inventoryApi.confirmGrn(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['inventory'] })
      setTarget(null)
    },
  })

  const columns = useMemo<ColumnDef<GrnDto>[]>(
    () => [
      {
        accessorKey: 'grnNo',
        header: 'GRN No.',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.grnNo}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'poNo',
        header: 'PO Ref',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">{row.original.poNo}</span>
        ),
        meta: { minWidth: 120 },
      },
      {
        accessorKey: 'supplierName',
        header: 'Supplier',
        cell: ({ row }) => (
          <span className="block max-w-[240px] truncate text-ink">{row.original.supplierName}</span>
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
        accessorKey: 'receiptDate',
        header: 'Receipt Date',
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.receiptDate}
          </span>
        ),
        meta: { minWidth: 115 },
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
            <PermissionGate permission="inventory:grn:confirm">
              <Button size="xs" variant="primary" onClick={() => setTarget(row.original)}>
                Confirm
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
            {tr('Phiếu nhập kho', 'Goods Receipt Notes')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Nhận hàng thực tế theo đơn đặt mua và tự động cập nhật giá vốn bình quân.',
              'Receive physical goods against approved POs and recalculate Moving Average Cost.',
            )}
          </p>
        </div>

        <PermissionGate permission="inventory:grn:write">
          <Button variant="primary">
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo phiếu nhập kho', 'New GRN')}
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
        emptyTitle={tr('Chưa có phiếu nhập kho nào.', 'No goods receipts found.')}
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
        title={`Confirm GRN ${target?.grnNo}?`}
        impactSummary="Increases on-hand stock, recalculates Moving Average Cost, appends immutable Stock Ledger IN movement, and posts DR 1200 Inventory / CR 2020 GRNI."
        confirmLabel="Confirm Receipt"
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
