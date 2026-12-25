import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Lock } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { accountingApi, type FiscalPeriodDto } from '@/api/accountingApi'
import { ConfirmActionDialog, DataTable, PermissionGate, StatusIndicator } from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

export function FiscalPeriodsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [target, setTarget] = useState<FiscalPeriodDto | null>(null)

  const query = useQuery({
    queryKey: ['accounting', 'periods'],
    queryFn: accountingApi.listPeriods,
    retry: false,
  })

  const closeMutation = useMutation({
    mutationFn: ({ id, reason }: { id: string; reason: string }) =>
      accountingApi.closePeriod(id, reason),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['accounting', 'periods'] })
      setTarget(null)
    },
  })

  const columns = useMemo<ColumnDef<FiscalPeriodDto>[]>(
    () => [
      { accessorKey: 'code', header: 'Period Code', cell: ({ row }) => <span className="font-mono text-[12px] font-semibold text-brand">{row.original.code}</span>, meta: { minWidth: 120 } },
      { accessorKey: 'startDate', header: 'Start Date', cell: ({ row }) => <span className="tabular-nums text-ink-secondary">{row.original.startDate}</span>, meta: { minWidth: 120 } },
      { accessorKey: 'endDate', header: 'End Date', cell: ({ row }) => <span className="tabular-nums text-ink-secondary">{row.original.endDate}</span>, meta: { minWidth: 120 } },
      { accessorKey: 'status', header: 'Status', cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 110 } },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 120, align: 'right' },
        cell: ({ row }) =>
          row.original.status === 'OPEN' ? (
            <PermissionGate permission="accounting:period:manage">
              <Button size="xs" variant="dangerOutline" onClick={() => setTarget(row.original)}>
                <Lock className="h-3 w-3" strokeWidth={1.7} />
                {tr('Đóng kỳ', 'Close Period')}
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
          {tr('Kỳ kế toán', 'Fiscal Periods')}
        </h1>
        <p className="mt-0.5 text-[13px] text-ink-secondary">
          {tr(
            'Khi đóng kỳ kế toán, mọi phát sinh nhập xuất, hóa đơn và bút toán trong tháng đó sẽ bị khóa.',
            'Closing a fiscal period blocks all postings dated inside that month across every ERP module.',
          )}
        </p>
      </div>

      <DataTable
        data={query.data ?? []}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle={tr('Chưa có kỳ kế toán nào.', 'No fiscal periods loaded.')}
      />

      <ConfirmActionDialog
        open={Boolean(target)}
        title={tr(`Đóng kỳ kế toán ${target?.code}?`, `Close Fiscal Period ${target?.code}?`)}
        impactSummary={tr(
          `Khóa toàn bộ giao dịch nhập kho, xuất kho, hóa đơn, thu chi và bút toán có ngày hạch toán trong kỳ ${target?.code}.`,
          `Blocks all GRN, DO, Invoice, Bill, Payment, and Journal postings dated inside ${target?.code}.`,
        )}
        confirmLabel={tr('Đóng kỳ kế toán', 'Close Period')}
        tone="danger"
        reasonRequired
        typedConfirmValue={target?.code}
        loading={closeMutation.isPending}
        onCancel={() => setTarget(null)}
        onConfirm={({ reason }) => {
          if (target) closeMutation.mutate({ id: target.id, reason: reason ?? '' })
        }}
      />
    </div>
  )
}
