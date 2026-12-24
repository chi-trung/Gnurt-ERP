import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { accountingApi, type PaymentDto } from '@/api/accountingApi'
import { ConfirmActionDialog, CurrencyText, DataTable, PermissionGate, StatusIndicator } from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { cn } from '@/lib/utils'

export function PaymentsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [tab, setTab] = useState<'RECEIPT' | 'PAYMENT'>('RECEIPT')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [target, setTarget] = useState<PaymentDto | null>(null)

  const query = useQuery({
    queryKey: ['accounting', 'payments', tab, { page, size }],
    queryFn: () => accountingApi.listPayments({ page, size, paymentType: tab }),
    retry: false,
  })

  const postMutation = useMutation({
    mutationFn: (id: string) => accountingApi.postPayment(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['accounting'] })
      setTarget(null)
    },
  })

  const columns = useMemo<ColumnDef<PaymentDto>[]>(
    () => [
      { accessorKey: 'paymentNo', header: 'No.', cell: ({ row }) => <span className="font-mono text-[12px] font-medium text-brand">{row.original.paymentNo}</span>, meta: { minWidth: 130 } },
      { accessorKey: 'partnerName', header: tab === 'RECEIPT' ? 'Customer' : 'Supplier', cell: ({ row }) => <span className="block max-w-[240px] truncate text-ink">{row.original.partnerName}</span>, meta: { minWidth: 200 } },
      { accessorKey: 'paymentMethod', header: 'Method', cell: ({ row }) => <span className="font-mono text-[11px] text-ink-secondary">{row.original.paymentMethod}</span>, meta: { minWidth: 120 } },
      { accessorKey: 'paymentDate', header: 'Date', cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.paymentDate}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'amount', header: 'Amount (VND)', cell: ({ row }) => <CurrencyText value={row.original.amount} />, meta: { minWidth: 140, align: 'right' } },
      { accessorKey: 'status', header: 'Status', cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 110 } },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 90, align: 'right' },
        cell: ({ row }) =>
          row.original.status === 'DRAFT' ? (
            <PermissionGate permission="accounting:payment:write">
              <Button size="xs" variant="primary" onClick={() => setTarget(row.original)}>Post</Button>
            </PermissionGate>
          ) : null,
      },
    ],
    [tab],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Phiếu thu / chi công nợ', 'Payments & Receipts')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr('Quản lý thu tiền khách hàng và thanh toán nhà cung cấp kèm phân bổ hóa đơn.', 'Unified customer receipts and supplier payments with invoice allocations.')}
          </p>
        </div>
        <PermissionGate permission="accounting:payment:write">
          <Button variant="primary">
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tab === 'RECEIPT' ? tr('Lập phiếu thu', 'New Receipt') : tr('Lập phiếu chi', 'New Payment')}
          </Button>
        </PermissionGate>
      </div>

      <div className="flex items-center gap-1 border-b border-border">
        {(['RECEIPT', 'PAYMENT'] as const).map((t) => (
          <button
            key={t}
            type="button"
            onClick={() => { setTab(t); setPage(0) }}
            className={cn(
              '-mb-px border-b-2 px-3 py-2 text-[12.5px] font-medium',
              tab === t ? 'border-brand text-brand' : 'border-transparent text-ink-secondary hover:text-ink',
            )}
          >
            {t === 'RECEIPT' ? tr('Phiếu thu khách hàng', 'Customer Receipts') : tr('Phiếu chi nhà cung cấp', 'Supplier Payments')}
          </button>
        ))}
      </div>

      <DataTable
        data={query.data?.items ?? []}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle={tr('Chưa có phiếu thu / chi nào.', 'No payments recorded.')}
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: setPage, onPageSizeChange: (s) => { setSize(s); setPage(0) } }}
      />

      <ConfirmActionDialog
        open={Boolean(target)}
        title={`Post ${target?.paymentType === 'RECEIPT' ? 'Receipt' : 'Payment'} ${target?.paymentNo}?`}
        impactSummary={
          target?.paymentType === 'RECEIPT'
            ? 'Updates allocated Sales Invoice paid status and posts DR 1010/1020 Cash or Bank / CR 1100 AR.'
            : 'Updates allocated Supplier Bill paid status and posts DR 2010 AP / CR 1010/1020 Cash or Bank.'
        }
        confirmLabel="Post"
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
