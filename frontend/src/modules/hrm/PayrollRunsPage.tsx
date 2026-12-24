import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { hrmApi, type PayrollRunDto } from '@/api/hrmApi'
import {
  ConfirmActionDialog,
  CurrencyText,
  DataTable,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

export function PayrollRunsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [target, setTarget] = useState<{
    row: PayrollRunDto
    action: 'approve' | 'post' | 'pay'
  } | null>(null)

  const query = useQuery({
    queryKey: ['hrm', 'payroll-runs'],
    queryFn: hrmApi.listPayrollRuns,
    retry: false,
  })

  const mutation = useMutation({
    mutationFn: ({ id, action }: { id: string; action: 'approve' | 'post' | 'pay' }) =>
      hrmApi.transitionPayroll(id, action),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['hrm', 'payroll-runs'] })
      setTarget(null)
    },
  })

  const columns = useMemo<ColumnDef<PayrollRunDto>[]>(
    () => [
      { accessorKey: 'payrollNo', header: 'Payroll No.', cell: ({ row }) => <span className="font-mono text-[12px] font-medium text-brand">{row.original.payrollNo}</span>, meta: { minWidth: 135 } },
      { accessorKey: 'periodMonth', header: 'Period', cell: ({ row }) => <span className="font-mono text-[12px] tabular-nums text-ink">{row.original.periodMonth}</span>, meta: { minWidth: 100 } },
      { accessorKey: 'totalGross', header: 'Gross Total', cell: ({ row }) => <CurrencyText value={row.original.totalGross} />, meta: { minWidth: 135, align: 'right' } },
      { accessorKey: 'totalDeduction', header: 'Deductions', cell: ({ row }) => <CurrencyText value={row.original.totalDeduction} />, meta: { minWidth: 130, align: 'right' } },
      { accessorKey: 'totalNet', header: 'Net Payout', cell: ({ row }) => <CurrencyText value={row.original.totalNet} className="font-semibold" />, meta: { minWidth: 135, align: 'right' } },
      { accessorKey: 'status', header: 'Status', cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 110 } },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 120, align: 'right' },
        cell: ({ row }) => (
          <PermissionGate permission="hrm:payroll:approve">
            {row.original.status === 'DRAFT' && (
              <Button size="xs" variant="primary" onClick={() => setTarget({ row: row.original, action: 'approve' })}>Approve</Button>
            )}
            {row.original.status === 'APPROVED' && (
              <Button size="xs" variant="primary" onClick={() => setTarget({ row: row.original, action: 'post' })}>Post GL</Button>
            )}
            {row.original.status === 'POSTED' && (
              <Button size="xs" variant="primary" onClick={() => setTarget({ row: row.original, action: 'pay' })}>Mark Paid</Button>
            )}
          </PermissionGate>
        ),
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
            {tr('Bảng lương hàng tháng', 'Payroll Runs')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Quy trình: Nháp → Duyệt → Ghi sổ kế toán → Đã chi trả.',
              'Monthly payroll workflow: Draft → Approve → Post GL → Mark Paid.',
            )}
          </p>
        </div>
        <PermissionGate permission="hrm:payroll:write">
          <Button variant="primary">
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo kỳ lương', 'New Payroll Run')}
          </Button>
        </PermissionGate>
      </div>

      <DataTable
        data={query.data ?? []}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle={tr('Chưa có bảng lương nào.', 'No payroll runs loaded.')}
      />

      <ConfirmActionDialog
        open={Boolean(target)}
        title={
          target?.action === 'approve'
            ? `Approve Payroll ${target.row.payrollNo}?`
            : target?.action === 'post'
              ? `Post Payroll ${target?.row.payrollNo} to GL?`
              : `Mark Payroll ${target?.row.payrollNo} as Paid?`
        }
        impactSummary={
          target?.action === 'approve'
            ? `Locks figures for period ${target.row.periodMonth} (Net payout: ${target.row.totalNet}).`
            : target?.action === 'post'
              ? 'Posts immutable balanced entry: DR 5110 Salaries Expense / CR 2210 Salaries Payable.'
              : 'Posts payout entry: DR 2210 Salaries Payable / CR 1020 Bank Account.'
        }
        confirmLabel={
          target?.action === 'approve' ? 'Approve' : target?.action === 'post' ? 'Post GL' : 'Mark Paid'
        }
        tone="primary"
        loading={mutation.isPending}
        onCancel={() => setTarget(null)}
        onConfirm={() => {
          if (target) mutation.mutate({ id: target.row.id, action: target.action })
        }}
      />
    </div>
  )
}
