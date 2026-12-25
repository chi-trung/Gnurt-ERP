import { useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Plus } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { hrmApi, type PayrollRunDto } from '@/api/hrmApi'
import {
  ConfirmActionDialog,
  CurrencyText,
  DataTable,
  PermissionGate,
  SlideOverDrawer,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

const PERIOD_MONTH_PATTERN = /^\d{4}-(0[1-9]|1[0-2])$/

export function PayrollRunsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [target, setTarget] = useState<{
    row: PayrollRunDto
    action: 'approve' | 'post' | 'pay'
  } | null>(null)
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [periodMonth, setPeriodMonth] = useState(() => dayjs().format('YYYY-MM'))
  const [formError, setFormError] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['hrm', 'payroll-runs'],
    queryFn: hrmApi.listPayrollRuns,
    retry: false,
  })

  const createMutation = useMutation({
    mutationFn: (month: string) => hrmApi.generatePayrollRun({ periodMonth: month }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['hrm', 'payroll-runs'] })
      setDrawerOpen(false)
      setFormError(null)
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const handleOpenCreate = () => {
    setPeriodMonth(dayjs().format('YYYY-MM'))
    setFormError(null)
    setDrawerOpen(true)
  }

  const handleSubmitCreate = (e: FormEvent) => {
    e.preventDefault()
    const normalized = periodMonth.trim()
    if (!PERIOD_MONTH_PATTERN.test(normalized)) {
      setFormError(
        tr('Kỳ lương phải có định dạng YYYY-MM hợp lệ.', 'Period month must be in YYYY-MM format.'),
      )
      return
    }
    setFormError(null)
    createMutation.mutate(normalized)
  }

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
              <Button size="xs" variant="primary" onClick={() => setTarget({ row: row.original, action: 'approve' })}>{tr('Duyệt', 'Approve')}</Button>
            )}
            {row.original.status === 'APPROVED' && (
              <Button size="xs" variant="primary" onClick={() => setTarget({ row: row.original, action: 'post' })}>{tr('Ghi sổ', 'Post GL')}</Button>
            )}
            {row.original.status === 'POSTED' && (
              <Button size="xs" variant="primary" onClick={() => setTarget({ row: row.original, action: 'pay' })}>{tr('Đã chi trả', 'Mark Paid')}</Button>
            )}
          </PermissionGate>
        ),
      },
    ],
    [tr],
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
          <Button variant="primary" onClick={handleOpenCreate}>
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

      <SlideOverDrawer
        open={drawerOpen}
        size="sm"
        title={tr('Tạo kỳ lương mới', 'Generate Payroll Run')}
        subtitle={tr(
          'Khởi tạo bảng lương Nháp từ danh sách nhân viên đang hoạt động.',
          'Creates a DRAFT payroll run from active employees.',
        )}
        onClose={() => {
          if (!createMutation.isPending) setDrawerOpen(false)
        }}
        footer={
          <>
            <Button variant="secondary" disabled={createMutation.isPending} onClick={() => setDrawerOpen(false)}>
              {tr('Hủy', 'Cancel')}
            </Button>
            <Button variant="primary" type="submit" form="payroll-create-form" loading={createMutation.isPending}>
              {tr('Tạo bảng lương', 'Generate Run')}
            </Button>
          </>
        }
      >
        <form id="payroll-create-form" onSubmit={handleSubmitCreate} className="space-y-4">
          {formError && (
            <div className="rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
              {formError}
            </div>
          )}

          <div className="space-y-1.5">
            <label htmlFor="payroll-period-month" className="block text-[12px] font-medium text-ink">
              {tr('Kỳ lương (Tháng/Năm)', 'Period Month (YYYY-MM)')} <span className="text-status-danger">*</span>
            </label>
            <input
              id="payroll-period-month"
              type="month"
              required
              value={periodMonth}
              onChange={(e) => setPeriodMonth(e.target.value)}
              className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[13px] tabular-nums text-ink focus:border-brand focus:outline-none"
            />
          </div>

          <div className="rounded-[3px] border border-border bg-canvas px-3 py-2.5 text-[12px] leading-relaxed text-ink-secondary">
            {tr(
              'Hệ thống sẽ tự động lấy toàn bộ nhân viên đang làm việc (ACTIVE), trừ số ngày nghỉ không lương đã duyệt trong tháng, và tạm tính BHXH/BHYT/BHTN (10,5%) cùng thuế TNCN.',
              'The system snapshots all ACTIVE employees, deducts approved unpaid leave days in the month, and calculates employee insurance (10.5%) plus PIT.',
            )}
          </div>
        </form>
      </SlideOverDrawer>

      <ConfirmActionDialog
        open={Boolean(target)}
        title={
          target?.action === 'approve'
            ? tr(`Phê duyệt bảng lương ${target.row.payrollNo}?`, `Approve Payroll ${target.row.payrollNo}?`)
            : target?.action === 'post'
              ? tr(`Ghi sổ bảng lương ${target?.row.payrollNo}?`, `Post Payroll ${target?.row.payrollNo} to GL?`)
              : tr(`Đánh dấu đã chi trả bảng lương ${target?.row.payrollNo}?`, `Mark Payroll ${target?.row.payrollNo} as Paid?`)
        }
        impactSummary={
          target?.action === 'approve'
            ? tr(
                `Khóa số liệu kỳ lương ${target.row.periodMonth} (Thực lãnh: ${target.row.totalNet}).`,
                `Locks figures for period ${target.row.periodMonth} (Net payout: ${target.row.totalNet}).`,
              )
            : target?.action === 'post'
              ? tr(
                  'Ghi bút toán cân bằng bất biến: Nợ chi phí lương (5110) / Có phải trả người lao động (2210).',
                  'Posts immutable balanced entry: DR 5110 Salaries Expense / CR 2210 Salaries Payable.',
                )
              : tr(
                  'Ghi bút toán chi trả: Nợ phải trả người lao động (2210) / Có tài khoản ngân hàng (1020).',
                  'Posts payout entry: DR 2210 Salaries Payable / CR 1020 Bank Account.',
                )
        }
        confirmLabel={
          target?.action === 'approve'
            ? tr('Phê duyệt', 'Approve')
            : target?.action === 'post'
              ? tr('Ghi sổ', 'Post GL')
              : tr('Đánh dấu đã trả', 'Mark Paid')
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
