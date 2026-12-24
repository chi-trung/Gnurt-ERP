import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { extractApiErrorMessage } from '@/api/http'
import { salesApi, type SalesReturnDto } from '@/api/salesApi'
import { ConfirmActionDialog, DataTable, PermissionGate, StatusIndicator } from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

export function SalesReturnsPage() {
  const tr = useTr()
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
      { accessorKey: 'returnNo', header: tr('Số phiếu trả', 'Return No.'), cell: ({ row }) => <span className="text-[12.5px] font-medium text-brand">{row.original.returnNo}</span>, meta: { minWidth: 130 } },
      { accessorKey: 'doNo', header: tr('Phiếu xuất gốc', 'Original DO'), cell: ({ row }) => <span className="text-[12px] text-ink-secondary">{row.original.doNo}</span>, meta: { minWidth: 120 } },
      { accessorKey: 'customerName', header: tr('Khách hàng', 'Customer'), cell: ({ row }) => <span className="block max-w-[220px] truncate text-ink">{row.original.customerName}</span>, meta: { minWidth: 180 } },
      { accessorKey: 'reason', header: tr('Lý do trả hàng', 'Reason'), cell: ({ row }) => <span className="block max-w-[240px] truncate text-ink-secondary">{row.original.reason}</span>, meta: { minWidth: 180 } },
      { accessorKey: 'returnDate', header: tr('Ngày trả', 'Date'), cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.returnDate}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'status', header: tr('Trạng thái', 'Status'), cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 130 } },
      {
        id: 'actions',
        header: tr('Thao tác', 'Actions'),
        enableSorting: false,
        meta: { minWidth: 100, align: 'right' },
        cell: ({ row }) =>
          row.original.status === 'APPROVED' ? (
            <PermissionGate permission="sales:return:approve">
              <Button size="xs" variant="primary" onClick={() => setTarget(row.original)}>
                {tr('Nhận lại', 'Receive')}
              </Button>
            </PermissionGate>
          ) : null,
      },
    ],
    [tr],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="border-b border-border pb-3">
        <h1 className="text-[20px] font-semibold tracking-tight text-ink">
          {tr('Phiếu trả hàng', 'Sales Returns')}
        </h1>
        <p className="mt-0.5 text-[13px] text-ink-secondary">
          {tr(
            'Khi nhận lại hàng sẽ hoàn tồn kho theo đúng giá vốn phiếu xuất gốc và đảo bút toán giá vốn.',
            'Receiving returns restores stock at original delivery unit cost and reverses COGS.',
          )}
        </p>
      </div>

      <DataTable
        data={query.data?.items ?? []}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle={tr('Chưa có phiếu trả hàng nào.', 'No sales returns found.')}
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: setPage, onPageSizeChange: (s) => { setSize(s); setPage(0) } }}
      />

      <ConfirmActionDialog
        open={Boolean(target)}
        title={tr(`Xác nhận nhận lại hàng ${target?.returnNo}?`, `Receive Sales Return ${target?.returnNo}?`)}
        impactSummary={tr(
          'Hoàn số lượng hàng trả về tồn kho theo giá vốn gốc và tạo bút toán đảo giá vốn.',
          'Restores returned quantity to warehouse stock at original unit cost and reverses COGS.',
        )}
        confirmLabel={tr('Xác nhận nhận lại', 'Confirm Receive')}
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
