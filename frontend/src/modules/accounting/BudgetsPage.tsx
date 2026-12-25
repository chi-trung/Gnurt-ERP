import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Info, Pencil, Plus, RotateCcw } from 'lucide-react'
import { accountingApi } from '@/api/accountingApi'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi } from '@/api/masterdataApi'
import {
  isEndpointUnavailable,
  phase7GovApi,
  type BudgetStatus,
  type BudgetVsActualRowDto,
  type SaveBudgetRequest,
} from '@/api/phase7GovApi'
import {
  CurrencyText,
  DataTable,
  PermissionGate,
  SlideOverDrawer,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { toast } from '@/stores/toastStore'
import { cn } from '@/lib/utils'

type StatusFilter = 'ALL' | BudgetStatus

const BUDGET_STATUS_META: Record<
  BudgetStatus,
  { vi: string; en: string; dotClass: string; barClass: string; textClass: string }
> = {
  OK: {
    vi: 'Trong hạn mức',
    en: 'OK',
    dotClass: 'bg-status-success',
    barClass: 'bg-status-success',
    textClass: 'text-ink',
  },
  WARNING: {
    vi: 'Cảnh báo',
    en: 'Warning',
    dotClass: 'bg-status-warning',
    barClass: 'bg-status-warning',
    textClass: 'text-status-warning',
  },
  EXCEEDED: {
    vi: 'Vượt ngân sách',
    en: 'Exceeded',
    dotClass: 'bg-status-danger',
    barClass: 'bg-status-danger',
    textClass: 'text-status-danger',
  },
}

function resolveBudgetStatus(pct: number, rawStatus?: string): BudgetStatus {
  if (rawStatus === 'OK' || rawStatus === 'WARNING' || rawStatus === 'EXCEEDED') {
    return rawStatus
  }
  if (pct > 100) return 'EXCEEDED'
  if (pct >= 90) return 'WARNING'
  return 'OK'
}

export function BudgetsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()

  const [fiscalPeriodId, setFiscalPeriodId] = useState('')
  const [departmentId, setDepartmentId] = useState('')
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('ALL')

  const [drawerOpen, setDrawerOpen] = useState(false)
  const [editingRow, setEditingRow] = useState<BudgetVsActualRowDto | null>(null)
  const [formPeriodId, setFormPeriodId] = useState('')
  const [formDepartmentId, setFormDepartmentId] = useState('')
  const [formAccountId, setFormAccountId] = useState('')
  const [formAmount, setFormAmount] = useState('')
  const [formThreshold, setFormThreshold] = useState('90')
  const [formNotes, setFormNotes] = useState('')
  const [formError, setFormError] = useState<string | null>(null)

  const periodsQuery = useQuery({
    queryKey: ['accounting', 'periods'],
    queryFn: accountingApi.listPeriods,
    retry: false,
    staleTime: 60_000,
  })

  const departmentsQuery = useQuery({
    queryKey: ['masterdata', 'departments'],
    queryFn: masterdataApi.listDepartments,
    retry: false,
    staleTime: 60_000,
  })

  const accountsQuery = useQuery({
    queryKey: ['masterdata', 'accounts'],
    queryFn: masterdataApi.listAccounts,
    enabled: drawerOpen,
    retry: false,
    staleTime: 60_000,
  })

  const periods = periodsQuery.data ?? []
  const departments = departmentsQuery.data ?? []

  useEffect(() => {
    if (!fiscalPeriodId && periods.length > 0) {
      const openPeriod = periods.find((p) => p.status === 'OPEN') ?? periods[0]
      setFiscalPeriodId(openPeriod.id)
    }
  }, [fiscalPeriodId, periods])

  const expenseAccounts = useMemo(() => {
    const all = accountsQuery.data ?? []
    const expenses = all.filter((a) => a.accountType === 'EXPENSE' && a.isActive)
    return expenses.length > 0 ? expenses : all.filter((a) => a.isPostable && a.isActive)
  }, [accountsQuery.data])

  const vsActualQuery = useQuery({
    queryKey: ['accounting', 'budgets', 'vs-actual', { fiscalPeriodId, departmentId }],
    queryFn: () =>
      phase7GovApi.getBudgetsVsActual({
        fiscalPeriodId: fiscalPeriodId || undefined,
        departmentId: departmentId || undefined,
      }),
    retry: false,
  })

  const rows = vsActualQuery.data ?? []

  const filteredRows = useMemo(() => {
    if (statusFilter === 'ALL') return rows
    return rows.filter((row) => {
      const pct = Number(row.utilizationPct || 0)
      return resolveBudgetStatus(pct, row.status) === statusFilter
    })
  }, [rows, statusFilter])

  const totals = useMemo(() => {
    let budget = 0
    let actual = 0
    let exceeded = 0
    let warning = 0
    for (const row of rows) {
      budget += Number(row.budgetAmount || 0)
      actual += Number(row.actualAmount || 0)
      const st = resolveBudgetStatus(Number(row.utilizationPct || 0), row.status)
      if (st === 'EXCEEDED') exceeded += 1
      else if (st === 'WARNING') warning += 1
    }
    return { budget, actual, remaining: budget - actual, exceeded, warning }
  }, [rows])

  const saveMutation = useMutation({
    mutationFn: (payload: SaveBudgetRequest) => {
      if (editingRow) {
        return phase7GovApi.updateBudget(editingRow.id, {
          ...payload,
          version: editingRow.version,
        })
      }
      return phase7GovApi.createBudget(payload)
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['accounting', 'budgets'] })
      setDrawerOpen(false)
      setEditingRow(null)
      setFormError(null)
      toast.success(
        editingRow
          ? tr('Đã cập nhật ngân sách', 'Budget updated')
          : tr('Đã thiết lập ngân sách', 'Budget created'),
      )
    },
    onError: (err) => {
      const parsed = extractApiErrorMessage(err)
      setFormError(parsed.message)
    },
  })

  const openCreateDrawer = () => {
    setEditingRow(null)
    setFormPeriodId(fiscalPeriodId || periods[0]?.id || '')
    setFormDepartmentId(departmentId || departments[0]?.id || '')
    setFormAccountId('')
    setFormAmount('')
    setFormThreshold('90')
    setFormNotes('')
    setFormError(null)
    setDrawerOpen(true)
  }

  const openEditDrawer = (row: BudgetVsActualRowDto) => {
    setEditingRow(row)
    setFormPeriodId(row.fiscalPeriodId)
    setFormDepartmentId(row.departmentId)
    setFormAccountId(row.accountId)
    setFormAmount(String(row.budgetAmount))
    setFormThreshold(String(row.warningThresholdPct ?? 90))
    setFormNotes(row.notes ?? '')
    setFormError(null)
    setDrawerOpen(true)
  }

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    if (!formPeriodId) {
      setFormError(tr('Vui lòng chọn kỳ kế toán.', 'Please select a fiscal period.'))
      return
    }
    if (!formDepartmentId) {
      setFormError(tr('Vui lòng chọn phòng ban.', 'Please select a department.'))
      return
    }
    if (!formAccountId) {
      setFormError(tr('Vui lòng chọn tài khoản chi phí.', 'Please select an expense account.'))
      return
    }
    const parsedAmount = Number(formAmount)
    if (!Number.isFinite(parsedAmount) || parsedAmount <= 0) {
      setFormError(tr('Hạn mức ngân sách phải lớn hơn 0.', 'Budget amount must be greater than zero.'))
      return
    }
    const parsedThreshold = Number(formThreshold)
    if (!Number.isFinite(parsedThreshold) || parsedThreshold <= 0 || parsedThreshold > 100) {
      setFormError(
        tr('Ngưỡng cảnh báo phải nằm trong khoảng 1–100%.', 'Warning threshold must be between 1% and 100%.'),
      )
      return
    }

    setFormError(null)
    saveMutation.mutate({
      fiscalPeriodId: formPeriodId,
      departmentId: formDepartmentId,
      accountId: formAccountId,
      budgetAmount: parsedAmount,
      warningThresholdPct: parsedThreshold,
      notes: formNotes.trim() || undefined,
    })
  }

  const columns = useMemo<ColumnDef<BudgetVsActualRowDto>[]>(
    () => [
      {
        id: 'department',
        header: () => tr('Phòng ban', 'Department'),
        meta: { minWidth: 170 },
        cell: ({ row }) => (
          <div className="min-w-0">
            <div className="truncate font-medium text-ink" title={row.original.departmentName}>
              {row.original.departmentName}
            </div>
            {row.original.departmentCode && (
              <div className="font-mono text-[10.5px] text-ink-muted">
                {row.original.departmentCode}
              </div>
            )}
          </div>
        ),
      },
      {
        id: 'account',
        header: () => tr('Tài khoản chi phí', 'Expense Account'),
        meta: { minWidth: 200 },
        cell: ({ row }) => (
          <div className="min-w-0 max-w-[240px]">
            <div className="font-mono text-[12px] font-semibold text-brand">
              {row.original.accountCode}
            </div>
            <div className="truncate text-[11.5px] text-ink-secondary" title={row.original.accountName}>
              {row.original.accountName}
            </div>
          </div>
        ),
      },
      {
        accessorKey: 'budgetAmount',
        header: () => tr('Ngân sách', 'Budget'),
        meta: { minWidth: 130, align: 'right' },
        cell: ({ row }) => <CurrencyText value={row.original.budgetAmount} />,
      },
      {
        accessorKey: 'actualAmount',
        header: () => tr('Thực chi', 'Actual'),
        meta: { minWidth: 130, align: 'right' },
        cell: ({ row }) => <CurrencyText value={row.original.actualAmount} className="font-medium" />,
      },
      {
        accessorKey: 'remainingAmount',
        header: () => tr('Còn lại', 'Remaining'),
        meta: { minWidth: 130, align: 'right' },
        cell: ({ row }) => <CurrencyText value={row.original.remainingAmount} />,
      },
      {
        id: 'utilization',
        header: () => tr('Tỷ lệ sử dụng', 'Utilization'),
        meta: { minWidth: 170 },
        cell: ({ row }) => {
          const pct = Number(row.original.utilizationPct || 0)
          const st = resolveBudgetStatus(pct, row.original.status)
          const meta = BUDGET_STATUS_META[st]
          const visualWidth = Math.min(Math.max(pct, 0), 100)

          return (
            <div className="flex items-center gap-2.5">
              <div className="h-2 flex-1 overflow-hidden rounded-[2px] border border-border/60 bg-surface-muted">
                <div
                  className={cn('h-full rounded-[1px] transition-all', meta.barClass)}
                  style={{ width: `${visualWidth}%` }}
                />
              </div>
              <span
                className={cn(
                  'w-[50px] shrink-0 text-right text-[11.5px] font-semibold tabular-nums',
                  meta.textClass,
                )}
              >
                {Number.isFinite(pct) ? `${pct.toFixed(1)}%` : '—'}
              </span>
            </div>
          )
        },
      },
      {
        id: 'status',
        header: () => tr('Trạng thái', 'Status'),
        meta: { minWidth: 120 },
        cell: ({ row }) => {
          const pct = Number(row.original.utilizationPct || 0)
          const st = resolveBudgetStatus(pct, row.original.status)
          const meta = BUDGET_STATUS_META[st]
          return (
            <span className={cn('inline-flex items-center gap-1.5 whitespace-nowrap text-[12px]', meta.textClass)}>
              <span className={cn('h-1.5 w-1.5 shrink-0 rounded-[1px]', meta.dotClass)} />
              <span>{tr(meta.vi, meta.en)}</span>
            </span>
          )
        },
      },
      {
        id: 'actions',
        header: () => tr('Thao tác', 'Actions'),
        enableSorting: false,
        meta: { minWidth: 80, align: 'right' },
        cell: ({ row }) => (
          <PermissionGate permission="accounting:period:manage">
            <Button size="xs" variant="ghost" onClick={() => openEditDrawer(row.original)}>
              <Pencil className="h-3 w-3" strokeWidth={1.7} />
              {tr('Sửa', 'Edit')}
            </Button>
          </PermissionGate>
        ),
      },
    ],
    [tr],
  )

  const parsedError = vsActualQuery.error ? extractApiErrorMessage(vsActualQuery.error) : null
  const errorUnavailable = vsActualQuery.error ? isEndpointUnavailable(vsActualQuery.error) : false

  return (
    <div className="min-w-0 space-y-4">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Ngân sách phòng ban', 'Departmental Budgets')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Theo dõi ngân sách so với chi phí thực tế theo kỳ kế toán và cảnh báo sớm khi vượt ngưỡng 90% / 100%.',
              'Monitor monthly budgets vs. actual posted expenses per department and receive variance alerts at 90% / 100%.',
            )}
          </p>
        </div>

        <PermissionGate permission="accounting:period:manage">
          <Button variant="primary" onClick={openCreateDrawer}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Thiết lập ngân sách', 'Set Budget')}
          </Button>
        </PermissionGate>
      </div>

      {/* Filters & Compact KPI Strip */}
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-[4px] border border-border bg-surface px-3.5 py-2.5">
        <div className="flex flex-wrap items-center gap-2">
          <select
            value={fiscalPeriodId}
            onChange={(e) => setFiscalPeriodId(e.target.value)}
            aria-label={tr('Kỳ kế toán', 'Fiscal period')}
            className="h-[30px] min-w-[150px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12px] text-ink focus:border-brand focus:outline-none"
          >
            <option value="">{tr('Tất cả kỳ kế toán', 'All fiscal periods')}</option>
            {periods.map((period) => (
              <option key={period.id} value={period.id}>
                {period.code} ({period.status === 'OPEN' ? tr('Mở', 'Open') : tr('Đóng', 'Closed')})
              </option>
            ))}
          </select>

          <select
            value={departmentId}
            onChange={(e) => setDepartmentId(e.target.value)}
            aria-label={tr('Phòng ban', 'Department')}
            className="h-[30px] min-w-[170px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12px] text-ink focus:border-brand focus:outline-none"
          >
            <option value="">{tr('Tất cả phòng ban', 'All departments')}</option>
            {departments.map((dept) => (
              <option key={dept.id} value={dept.id}>
                {dept.code} — {dept.name}
              </option>
            ))}
          </select>
        </div>

        <div className="flex flex-wrap items-center gap-1">
          {(
            [
              { id: 'ALL', vi: 'Tất cả', en: 'All' },
              { id: 'OK', vi: 'Trong hạn mức', en: 'OK (<90%)' },
              { id: 'WARNING', vi: 'Cảnh báo', en: 'Warning (90–100%)' },
              { id: 'EXCEEDED', vi: 'Vượt ngưỡng', en: 'Exceeded (>100%)' },
            ] as const
          ).map((item) => (
            <button
              key={item.id}
              type="button"
              onClick={() => setStatusFilter(item.id)}
              className={cn(
                'h-[28px] rounded-[3px] border px-2.5 text-[11.5px] font-medium transition-colors',
                statusFilter === item.id
                  ? 'border-brand bg-brand-subtle text-brand'
                  : 'border-border bg-surface text-ink-secondary hover:bg-canvas',
              )}
            >
              {tr(item.vi, item.en)}
            </button>
          ))}
        </div>
      </div>

      {/* KPI Summary Strip */}
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <div className="rounded-[4px] border border-border bg-surface px-3.5 py-2.5">
          <div className="text-[11px] font-medium uppercase tracking-wide text-ink-muted">
            {tr('Tổng ngân sách', 'Total Budget')}
          </div>
          <div className="mt-1 text-[16px] font-semibold">
            <CurrencyText value={totals.budget} />
          </div>
        </div>
        <div className="rounded-[4px] border border-border bg-surface px-3.5 py-2.5">
          <div className="text-[11px] font-medium uppercase tracking-wide text-ink-muted">
            {tr('Tổng thực chi', 'Total Actual')}
          </div>
          <div className="mt-1 text-[16px] font-semibold">
            <CurrencyText value={totals.actual} />
          </div>
        </div>
        <div className="rounded-[4px] border border-border bg-surface px-3.5 py-2.5">
          <div className="text-[11px] font-medium uppercase tracking-wide text-ink-muted">
            {tr('Còn lại', 'Remaining')}
          </div>
          <div className="mt-1 text-[16px] font-semibold">
            <CurrencyText value={totals.remaining} />
          </div>
        </div>
        <div className="rounded-[4px] border border-border bg-surface px-3.5 py-2.5">
          <div className="text-[11px] font-medium uppercase tracking-wide text-ink-muted">
            {tr('Cảnh báo / Vượt mức', 'Warning / Exceeded')}
          </div>
          <div className="mt-1 flex items-center gap-3 text-[16px] font-semibold tabular-nums">
            <span className="text-status-warning">{totals.warning}</span>
            <span className="text-border-strong">/</span>
            <span className="text-status-danger">{totals.exceeded}</span>
          </div>
        </div>
      </div>

      {/* Calm Sapphire Notice when API is not yet live */}
      {parsedError && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-[4px] border border-[#c8dcf3] bg-[#f4f8fd] px-3.5 py-2.5 text-[12px] text-ink-secondary">
          <div className="flex min-w-0 items-center gap-2">
            <Info className="h-4 w-4 shrink-0 text-[#1d4e89]" strokeWidth={1.7} />
            <span className="min-w-0">
              <strong className="font-medium text-ink">
                {errorUnavailable
                  ? tr(
                      'Dịch vụ kiểm soát ngân sách phòng ban chưa khả dụng.',
                      'Departmental budget service is not yet available on this environment.',
                    )
                  : parsedError.message}
              </strong>
              {errorUnavailable && (
                <span className="ml-1.5 text-ink-secondary">
                  {tr(
                    'Endpoint /api/v1/accounting/budgets/vs-actual chưa phản hồi (404 / Offline). Vui lòng thử lại sau khi backend hoàn tất.',
                    'Endpoint /api/v1/accounting/budgets/vs-actual is unreachable (404 / Offline). Retry once the backend slice is live.',
                  )}
                </span>
              )}
            </span>
          </div>
          <Button size="xs" variant="secondary" onClick={() => vsActualQuery.refetch()}>
            <RotateCcw className="h-3 w-3" strokeWidth={1.7} />
            {tr('Thử lại', 'Retry')}
          </Button>
        </div>
      )}

      {/* Main Table */}
      <DataTable
        data={filteredRows}
        columns={columns}
        loading={vsActualQuery.isLoading}
        emptyTitle={tr(
          'Chưa có hạn mức ngân sách nào cho bộ lọc hiện tại.',
          'No departmental budgets configured for the selected filters.',
        )}
      />

      {/* Set / Edit Budget Drawer */}
      <SlideOverDrawer
        open={drawerOpen}
        size="md"
        title={
          editingRow
            ? tr('Cập nhật hạn mức ngân sách', 'Update Budget')
            : tr('Thiết lập ngân sách phòng ban', 'Set Departmental Budget')
        }
        subtitle={tr(
          'Áp dụng cho cặp (Kỳ kế toán, Phòng ban, Tài khoản chi phí).',
          'Configured per unique (Fiscal Period, Department, Expense Account).',
        )}
        onClose={() => {
          if (!saveMutation.isPending) setDrawerOpen(false)
        }}
        footer={
          <>
            <Button
              variant="secondary"
              disabled={saveMutation.isPending}
              onClick={() => setDrawerOpen(false)}
            >
              {tr('Hủy', 'Cancel')}
            </Button>
            <Button
              variant="primary"
              type="submit"
              form="budget-form"
              loading={saveMutation.isPending}
            >
              {editingRow ? tr('Lưu thay đổi', 'Save Changes') : tr('Lưu ngân sách', 'Save Budget')}
            </Button>
          </>
        }
      >
        <form id="budget-form" onSubmit={handleSubmit} className="space-y-4">
          {formError && (
            <div className="rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
              {formError}
            </div>
          )}

          <div className="space-y-1">
            <label htmlFor="budget-period" className="block text-[12px] font-medium text-ink">
              {tr('Kỳ kế toán', 'Fiscal Period')} <span className="text-status-danger">*</span>
            </label>
            <select
              id="budget-period"
              required
              disabled={Boolean(editingRow)}
              value={formPeriodId}
              onChange={(e) => setFormPeriodId(e.target.value)}
              className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none disabled:bg-surface-muted disabled:text-ink-muted"
            >
              <option value="">{tr('-- Chọn kỳ kế toán --', '-- Select fiscal period --')}</option>
              {periods.map((period) => (
                <option key={period.id} value={period.id}>
                  {period.code} ({period.startDate} → {period.endDate})
                </option>
              ))}
            </select>
          </div>

          <div className="space-y-1">
            <label htmlFor="budget-dept" className="block text-[12px] font-medium text-ink">
              {tr('Phòng ban', 'Department')} <span className="text-status-danger">*</span>
            </label>
            <select
              id="budget-dept"
              required
              disabled={Boolean(editingRow)}
              value={formDepartmentId}
              onChange={(e) => setFormDepartmentId(e.target.value)}
              className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none disabled:bg-surface-muted disabled:text-ink-muted"
            >
              <option value="">{tr('-- Chọn phòng ban --', '-- Select department --')}</option>
              {departments.map((dept) => (
                <option key={dept.id} value={dept.id}>
                  {dept.code} — {dept.name}
                </option>
              ))}
            </select>
          </div>

          <div className="space-y-1">
            <label htmlFor="budget-account" className="block text-[12px] font-medium text-ink">
              {tr('Tài khoản chi phí', 'Expense Account')} <span className="text-status-danger">*</span>
            </label>
            <select
              id="budget-account"
              required
              disabled={Boolean(editingRow)}
              value={formAccountId}
              onChange={(e) => setFormAccountId(e.target.value)}
              className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none disabled:bg-surface-muted disabled:text-ink-muted"
            >
              <option value="">
                {accountsQuery.isLoading
                  ? tr('Đang tải tài khoản...', 'Loading accounts...')
                  : tr('-- Chọn tài khoản chi phí --', '-- Select expense account --')}
              </option>
              {expenseAccounts.map((acct) => (
                <option key={acct.id} value={acct.id}>
                  {acct.code} — {acct.name}
                </option>
              ))}
            </select>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1">
              <label htmlFor="budget-amount" className="block text-[12px] font-medium text-ink">
                {tr('Hạn mức (VND)', 'Budget Amount (VND)')} <span className="text-status-danger">*</span>
              </label>
              <input
                id="budget-amount"
                type="number"
                min="1"
                step="any"
                required
                value={formAmount}
                onChange={(e) => setFormAmount(e.target.value)}
                placeholder="0"
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-right text-[13px] tabular-nums text-ink focus:border-brand focus:outline-none"
              />
            </div>

            <div className="space-y-1">
              <label htmlFor="budget-threshold" className="block text-[12px] font-medium text-ink">
                {tr('Ngưỡng cảnh báo (%)', 'Warning Threshold (%)')}
              </label>
              <input
                id="budget-threshold"
                type="number"
                min="1"
                max="100"
                step="1"
                value={formThreshold}
                onChange={(e) => setFormThreshold(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-right text-[13px] tabular-nums text-ink focus:border-brand focus:outline-none"
              />
            </div>
          </div>

          <div className="space-y-1">
            <label htmlFor="budget-notes" className="block text-[12px] font-medium text-ink">
              {tr('Ghi chú', 'Notes')}
            </label>
            <textarea
              id="budget-notes"
              rows={3}
              value={formNotes}
              onChange={(e) => setFormNotes(e.target.value)}
              placeholder={tr('Cơ sở lập ngân sách, lưu ý điều chỉnh...', 'Budget rationale or notes...')}
              className="w-full resize-none rounded-[3px] border border-border-strong bg-surface px-2.5 py-2 text-[12.5px] text-ink focus:border-brand focus:outline-none"
            />
          </div>
        </form>
      </SlideOverDrawer>
    </div>
  )
}
