import { Fragment, useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import {
  ArrowDown,
  ArrowRight,
  ArrowUp,
  Info,
  Pencil,
  Plus,
  RotateCcw,
  Trash2,
} from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { identityApi } from '@/api/identityApi'
import {
  isEndpointUnavailable,
  phase7GovApi,
  type ApprovalDocType,
  type ApprovalRuleDto,
  type SaveApprovalRuleRequest,
} from '@/api/phase7GovApi'
import {
  CurrencyText,
  DataTable,
  PermissionGate,
  SlideOverDrawer,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { toast } from '@/stores/toastStore'
import { cn } from '@/lib/utils'

interface DraftStep {
  key: string
  requiredRoleCode: string
  stepLabel: string
}

const DOC_TYPES: Array<{ id: ApprovalDocType; vi: string; en: string }> = [
  { id: 'PR', vi: 'Đề nghị mua (PR)', en: 'Purchase Req (PR)' },
  { id: 'PO', vi: 'Đơn mua hàng (PO)', en: 'Purchase Order (PO)' },
  { id: 'SO', vi: 'Đơn bán hàng (SO)', en: 'Sales Order (SO)' },
  { id: 'STOCK_ADJUSTMENT', vi: 'Điều chỉnh kho', en: 'Stock Adjustment' },
  { id: 'LEAVE_REQUEST', vi: 'Đơn nghỉ phép', en: 'Leave Request' },
]

const FALLBACK_ROLES = [
  'ADMIN',
  'DIRECTOR',
  'ACCOUNTANT',
  'PURCHASING',
  'SALES',
  'WAREHOUSE',
  'HR',
]

function createStepKey(): string {
  return `step-${Date.now()}-${Math.random().toString(16).slice(2, 8)}`
}

export function ApprovalRulesPage() {
  const tr = useTr()
  const queryClient = useQueryClient()

  const [docTypeFilter, setDocTypeFilter] = useState<'ALL' | ApprovalDocType>('ALL')
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [editingRule, setEditingRule] = useState<ApprovalRuleDto | null>(null)

  const [code, setCode] = useState('')
  const [name, setName] = useState('')
  const [docType, setDocType] = useState<ApprovalDocType>('PO')
  const [minAmount, setMinAmount] = useState('0')
  const [maxAmount, setMaxAmount] = useState('')
  const [priority, setPriority] = useState('10')
  const [isActive, setIsActive] = useState(true)
  const [steps, setSteps] = useState<DraftStep[]>([
    { key: createStepKey(), requiredRoleCode: 'DIRECTOR', stepLabel: 'Director Approval' },
  ])
  const [formError, setFormError] = useState<string | null>(null)

  const rulesQuery = useQuery({
    queryKey: ['approvals', 'rules'],
    queryFn: phase7GovApi.listApprovalRules,
    retry: false,
  })

  const rolesQuery = useQuery({
    queryKey: ['identity', 'roles'],
    queryFn: identityApi.listRoles,
    enabled: drawerOpen,
    retry: false,
    staleTime: 60_000,
  })

  const roleOptions = useMemo(() => {
    const loaded = (rolesQuery.data ?? []).map((r) => ({ code: r.code, name: r.name }))
    if (loaded.length > 0) return loaded
    return FALLBACK_ROLES.map((r) => ({ code: r, name: r }))
  }, [rolesQuery.data])

  const rules = rulesQuery.data ?? []

  const filteredRules = useMemo(() => {
    const list =
      docTypeFilter === 'ALL'
        ? rules
        : rules.filter((rule) => rule.docType === docTypeFilter)
    return [...list].sort((a, b) => {
      if (a.docType !== b.docType) return a.docType.localeCompare(b.docType)
      return a.priority - b.priority
    })
  }, [rules, docTypeFilter])

  const saveMutation = useMutation({
    mutationFn: (payload: SaveApprovalRuleRequest) => {
      if (editingRule) {
        return phase7GovApi.updateApprovalRule(editingRule.id, payload)
      }
      return phase7GovApi.createApprovalRule(payload)
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['approvals', 'rules'] })
      setDrawerOpen(false)
      setEditingRule(null)
      setFormError(null)
      toast.success(
        editingRule
          ? tr('Đã cập nhật quy tắc phê duyệt', 'Approval rule updated')
          : tr('Đã tạo quy tắc phê duyệt mới', 'Approval rule created'),
      )
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const openCreateDrawer = () => {
    setEditingRule(null)
    setCode('')
    setName('')
    setDocType(docTypeFilter === 'ALL' ? 'PO' : docTypeFilter)
    setMinAmount('0')
    setMaxAmount('')
    setPriority('10')
    setIsActive(true)
    setSteps([
      {
        key: createStepKey(),
        requiredRoleCode: roleOptions[0]?.code ?? 'DIRECTOR',
        stepLabel: tr('Phê duyệt cấp 1', 'Level 1 Approval'),
      },
    ])
    setFormError(null)
    setDrawerOpen(true)
  }

  const openEditDrawer = (rule: ApprovalRuleDto) => {
    setEditingRule(rule)
    setCode(rule.code)
    setName(rule.name)
    setDocType(rule.docType)
    setMinAmount(String(rule.minAmount ?? 0))
    setMaxAmount(
      rule.maxAmount !== null && rule.maxAmount !== undefined ? String(rule.maxAmount) : '',
    )
    setPriority(String(rule.priority ?? 10))
    setIsActive(rule.isActive)
    const sorted = [...rule.steps].sort((a, b) => a.stepOrder - b.stepOrder)
    setSteps(
      sorted.length > 0
        ? sorted.map((s) => ({
            key: createStepKey(),
            requiredRoleCode: s.requiredRoleCode,
            stepLabel: s.stepLabel,
          }))
        : [
            {
              key: createStepKey(),
              requiredRoleCode: 'DIRECTOR',
              stepLabel: tr('Phê duyệt cấp 1', 'Level 1 Approval'),
            },
          ],
    )
    setFormError(null)
    setDrawerOpen(true)
  }

  const addStep = () => {
    setSteps((prev) => [
      ...prev,
      {
        key: createStepKey(),
        requiredRoleCode: 'DIRECTOR',
        stepLabel: tr(`Phê duyệt cấp ${prev.length + 1}`, `Level ${prev.length + 1} Approval`),
      },
    ])
  }

  const removeStep = (key: string) => {
    setSteps((prev) => (prev.length <= 1 ? prev : prev.filter((s) => s.key !== key)))
  }

  const moveStep = (index: number, direction: -1 | 1) => {
    const targetIdx = index + direction
    if (targetIdx < 0 || targetIdx >= steps.length) return
    setSteps((prev) => {
      const next = [...prev]
      const temp = next[index]
      next[index] = next[targetIdx]
      next[targetIdx] = temp
      return next
    })
  }

  const updateStep = (key: string, patch: Partial<Omit<DraftStep, 'key'>>) => {
    setSteps((prev) => prev.map((s) => (s.key === key ? { ...s, ...patch } : s)))
  }

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    if (!code.trim()) {
      setFormError(tr('Vui lòng nhập mã quy tắc.', 'Rule code is required.'))
      return
    }
    if (!name.trim()) {
      setFormError(tr('Vui lòng nhập tên quy tắc.', 'Rule name is required.'))
      return
    }
    const parsedMin = Number(minAmount)
    if (!Number.isFinite(parsedMin) || parsedMin < 0) {
      setFormError(tr('Ngưỡng tối thiểu phải >= 0.', 'Minimum amount must be 0 or greater.'))
      return
    }
    const parsedMax = maxAmount.trim() === '' ? null : Number(maxAmount)
    if (parsedMax !== null && (!Number.isFinite(parsedMax) || parsedMax < parsedMin)) {
      setFormError(
        tr(
          'Ngưỡng tối đa phải lớn hơn hoặc bằng ngưỡng tối thiểu.',
          'Maximum amount must be greater than or equal to minimum amount.',
        ),
      )
      return
    }
    const parsedPriority = Number(priority)
    if (!Number.isFinite(parsedPriority)) {
      setFormError(tr('Thứ tự ưu tiên không hợp lệ.', 'Priority must be a valid number.'))
      return
    }
    if (steps.length === 0 || steps.some((s) => !s.requiredRoleCode.trim())) {
      setFormError(tr('Mỗi bước phải chọn vai trò phê duyệt.', 'Every step requires an approver role.'))
      return
    }

    setFormError(null)
    saveMutation.mutate({
      code: code.trim().toUpperCase(),
      name: name.trim(),
      docType,
      minAmount: parsedMin,
      maxAmount: parsedMax,
      priority: Math.round(parsedPriority),
      isActive,
      steps: steps.map((s, idx) => ({
        stepOrder: idx + 1,
        requiredRoleCode: s.requiredRoleCode.trim(),
        stepLabel: s.stepLabel.trim() || `${s.requiredRoleCode} (Step ${idx + 1})`,
      })),
    })
  }

  const columns = useMemo<ColumnDef<ApprovalRuleDto>[]>(
    () => [
      {
        id: 'rule',
        header: () => tr('Quy tắc', 'Rule'),
        meta: { minWidth: 200 },
        cell: ({ row }) => (
          <div className="min-w-0 max-w-[230px]">
            <div className="font-mono text-[12px] font-semibold text-brand">
              {row.original.code}
            </div>
            <div className="truncate text-[12px] text-ink" title={row.original.name}>
              {row.original.name}
            </div>
          </div>
        ),
      },
      {
        accessorKey: 'docType',
        header: () => tr('Loại chứng từ', 'Doc Type'),
        meta: { minWidth: 135 },
        cell: ({ row }) => (
          <span className="inline-flex rounded-[3px] border border-border-strong bg-canvas px-2 py-0.5 font-mono text-[11px] font-medium text-ink">
            {row.original.docType}
          </span>
        ),
      },
      {
        id: 'threshold',
        header: () => tr('Ngưỡng giá trị (VND)', 'Amount Threshold (VND)'),
        meta: { minWidth: 195, align: 'right' },
        cell: ({ row }) => {
          const hasMax =
            row.original.maxAmount !== null && row.original.maxAmount !== undefined
          return (
            <div className="inline-flex items-center justify-end gap-1.5 whitespace-nowrap text-[12px] tabular-nums">
              <CurrencyText value={row.original.minAmount} showSymbol={false} />
              <span className="text-ink-muted">–</span>
              {hasMax ? (
                <CurrencyText value={row.original.maxAmount} showSymbol={false} />
              ) : (
                <span className="text-ink-muted">{tr('Không giới hạn', '∞')}</span>
              )}
            </div>
          )
        },
      },
      {
        id: 'steps',
        header: () => tr('Chuỗi phê duyệt', 'Approval Chain'),
        enableSorting: false,
        meta: { minWidth: 280 },
        cell: ({ row }) => {
          const ordered = [...row.original.steps].sort((a, b) => a.stepOrder - b.stepOrder)
          if (ordered.length === 0) {
            return <span className="text-[12px] text-ink-muted">—</span>
          }
          return (
            <div className="flex flex-wrap items-center gap-1.5 py-0.5">
              {ordered.map((step, idx) => (
                <Fragment key={step.id ?? `${row.original.id}-${step.stepOrder}`}>
                  {idx > 0 && (
                    <ArrowRight
                      className="h-3 w-3 shrink-0 text-ink-muted"
                      strokeWidth={1.8}
                    />
                  )}
                  <div
                    className="inline-flex items-center gap-1.5 rounded-[3px] border border-border bg-surface px-2 py-0.5 text-[11px]"
                    title={step.stepLabel}
                  >
                    <span className="rounded-[2px] bg-brand-subtle px-1 font-mono text-[10px] font-semibold tabular-nums text-brand">
                      S{step.stepOrder}
                    </span>
                    <span className="font-medium text-ink">{step.requiredRoleCode}</span>
                  </div>
                </Fragment>
              ))}
            </div>
          )
        },
      },
      {
        accessorKey: 'priority',
        header: () => tr('Ưu tiên', 'Priority'),
        meta: { minWidth: 75, align: 'center' },
        cell: ({ row }) => (
          <span className="font-mono text-[12px] tabular-nums text-ink-secondary">
            {row.original.priority}
          </span>
        ),
      },
      {
        accessorKey: 'isActive',
        header: () => tr('Trạng thái', 'Status'),
        meta: { minWidth: 120 },
        cell: ({ row }) => (
          <StatusIndicator status={row.original.isActive ? 'ACTIVE' : 'INACTIVE'} />
        ),
      },
      {
        id: 'actions',
        header: () => tr('Thao tác', 'Actions'),
        enableSorting: false,
        meta: { minWidth: 80, align: 'right' },
        cell: ({ row }) => (
          <PermissionGate permission="identity:role:manage">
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

  const parsedError = rulesQuery.error ? extractApiErrorMessage(rulesQuery.error) : null
  const errorUnavailable = rulesQuery.error ? isEndpointUnavailable(rulesQuery.error) : false

  return (
    <div className="min-w-0 space-y-4">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Quy tắc phê duyệt đa cấp', 'Approval Rules Engine')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Cấu hình chuỗi duyệt nhiều cấp theo loại chứng từ và ngưỡng giá trị (ví dụ: PO > 100 triệu → Giám đốc → Kế toán trưởng).',
              'Configure multi-level approval chains by document type and amount thresholds (e.g., PO > 100M → Director → Accountant).',
            )}
          </p>
        </div>

        <PermissionGate permission="identity:role:manage">
          <Button variant="primary" onClick={openCreateDrawer}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Thêm quy tắc', 'New Rule')}
          </Button>
        </PermissionGate>
      </div>

      {/* Document Type Filter Tabs */}
      <div className="flex flex-wrap items-center gap-1 border-b border-border">
        <button
          type="button"
          onClick={() => setDocTypeFilter('ALL')}
          className={cn(
            '-mb-px border-b-2 px-3 py-2 text-[12px] font-medium transition-colors',
            docTypeFilter === 'ALL'
              ? 'border-brand text-brand'
              : 'border-transparent text-ink-secondary hover:text-ink',
          )}
        >
          {tr('Tất cả chứng từ', 'All Documents')} ({rules.length})
        </button>
        {DOC_TYPES.map((dt) => (
          <button
            key={dt.id}
            type="button"
            onClick={() => setDocTypeFilter(dt.id)}
            className={cn(
              '-mb-px border-b-2 px-3 py-2 text-[12px] font-medium transition-colors',
              docTypeFilter === dt.id
                ? 'border-brand text-brand'
                : 'border-transparent text-ink-secondary hover:text-ink',
            )}
          >
            {tr(dt.vi, dt.en)}
          </button>
        ))}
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
                      'Dịch vụ quy tắc phê duyệt đa cấp chưa sẵn sàng.',
                      'Approval rules engine API is not yet available on this environment.',
                    )
                  : parsedError.message}
              </strong>
              {errorUnavailable && (
                <span className="ml-1.5 text-ink-secondary">
                  {tr(
                    'Endpoint /api/v1/approvals/rules chưa phản hồi (404 / Offline). Vui lòng thử lại sau.',
                    'Endpoint /api/v1/approvals/rules is unreachable (404 / Offline). Retry once the backend slice is deployed.',
                  )}
                </span>
              )}
            </span>
          </div>
          <Button size="xs" variant="secondary" onClick={() => rulesQuery.refetch()}>
            <RotateCcw className="h-3 w-3" strokeWidth={1.7} />
            {tr('Thử lại', 'Retry')}
          </Button>
        </div>
      )}

      {/* Rules Matrix Table */}
      <DataTable
        data={filteredRules}
        columns={columns}
        loading={rulesQuery.isLoading}
        emptyTitle={tr(
          'Chưa có quy tắc phê duyệt nào cho loại chứng từ này.',
          'No approval rules configured for this document type.',
        )}
      />

      {/* New / Edit Rule Drawer with Dynamic Step Builder */}
      <SlideOverDrawer
        open={drawerOpen}
        size="lg"
        title={
          editingRule
            ? tr(`Chỉnh sửa quy tắc ${editingRule.code}`, `Edit Rule ${editingRule.code}`)
            : tr('Thêm quy tắc phê duyệt mới', 'New Approval Rule')
        }
        subtitle={tr(
          'Xác định điều kiện áp dụng và sắp xếp thứ tự các bước duyệt từ Step 1 → Step N.',
          'Define matching conditions and arrange sequential approval steps from Step 1 → Step N.',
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
              form="approval-rule-form"
              loading={saveMutation.isPending}
            >
              {editingRule ? tr('Lưu thay đổi', 'Save Changes') : tr('Tạo quy tắc', 'Create Rule')}
            </Button>
          </>
        }
      >
        <form id="approval-rule-form" onSubmit={handleSubmit} className="space-y-4">
          {formError && (
            <div className="rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
              {formError}
            </div>
          )}

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1">
              <label htmlFor="rule-code" className="block text-[12px] font-medium text-ink">
                {tr('Mã quy tắc', 'Rule Code')} <span className="text-status-danger">*</span>
              </label>
              <input
                id="rule-code"
                type="text"
                required
                disabled={Boolean(editingRule)}
                value={code}
                onChange={(e) => setCode(e.target.value.toUpperCase())}
                placeholder="PO_OVER_100M"
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 font-mono text-[12.5px] text-ink focus:border-brand focus:outline-none disabled:bg-surface-muted disabled:text-ink-muted"
              />
            </div>

            <div className="space-y-1">
              <label htmlFor="rule-doctype" className="block text-[12px] font-medium text-ink">
                {tr('Loại chứng từ', 'Document Type')} <span className="text-status-danger">*</span>
              </label>
              <select
                id="rule-doctype"
                value={docType}
                onChange={(e) => setDocType(e.target.value as ApprovalDocType)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
              >
                {DOC_TYPES.map((dt) => (
                  <option key={dt.id} value={dt.id}>
                    {tr(dt.vi, dt.en)}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="space-y-1">
            <label htmlFor="rule-name" className="block text-[12px] font-medium text-ink">
              {tr('Tên quy tắc', 'Rule Name')} <span className="text-status-danger">*</span>
            </label>
            <input
              id="rule-name"
              type="text"
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder={tr('Ví dụ: Đơn mua hàng trên 100 triệu VND', 'e.g., Purchase Order above 100M VND')}
              className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
            />
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div className="space-y-1">
              <label htmlFor="rule-min" className="block text-[12px] font-medium text-ink">
                {tr('Tối thiểu (VND)', 'Min Amount (VND)')}
              </label>
              <input
                id="rule-min"
                type="number"
                min="0"
                step="any"
                required
                value={minAmount}
                onChange={(e) => setMinAmount(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-right text-[12.5px] tabular-nums text-ink focus:border-brand focus:outline-none"
              />
            </div>

            <div className="space-y-1">
              <label htmlFor="rule-max" className="block text-[12px] font-medium text-ink">
                {tr('Tối đa (VND)', 'Max Amount (VND)')}
              </label>
              <input
                id="rule-max"
                type="number"
                min="0"
                step="any"
                value={maxAmount}
                onChange={(e) => setMaxAmount(e.target.value)}
                placeholder={tr('Để trống = ∞', 'Empty = ∞')}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-right text-[12.5px] tabular-nums text-ink focus:border-brand focus:outline-none"
              />
            </div>

            <div className="space-y-1">
              <label htmlFor="rule-priority" className="block text-[12px] font-medium text-ink">
                {tr('Độ ưu tiên', 'Priority')}
              </label>
              <input
                id="rule-priority"
                type="number"
                step="1"
                value={priority}
                onChange={(e) => setPriority(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-right text-[12.5px] tabular-nums text-ink focus:border-brand focus:outline-none"
              />
            </div>
          </div>

          <label className="flex cursor-pointer items-center gap-2 rounded-[4px] border border-border bg-canvas/50 px-3 py-2 text-[12.5px] text-ink">
            <input
              type="checkbox"
              checked={isActive}
              onChange={(e) => setIsActive(e.target.checked)}
              className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
            />
            <span>{tr('Kích hoạt quy tắc này ngay khi lưu', 'Active rule (evaluated on submit)')}</span>
          </label>

          {/* Dynamic Step Builder */}
          <div className="space-y-2.5 rounded-[4px] border border-border bg-canvas/40 p-3.5">
            <div className="flex items-center justify-between gap-2">
              <div>
                <div className="text-[12px] font-semibold uppercase tracking-wide text-ink">
                  {tr('Các bước phê duyệt tuần tự', 'Sequential Approval Steps')}
                </div>
                <p className="text-[11px] text-ink-muted">
                  {tr(
                    'Chứng từ sẽ lần lượt đi qua từng bước. ADMIN luôn có quyền ghi đè.',
                    'Documents advance step-by-step. ADMIN can always override any step.',
                  )}
                </p>
              </div>
              <Button size="xs" variant="secondary" onClick={addStep}>
                <Plus className="h-3 w-3" strokeWidth={1.8} />
                {tr('Thêm bước', 'Add Step')}
              </Button>
            </div>

            <div className="space-y-2">
              {steps.map((step, idx) => (
                <div
                  key={step.key}
                  className="grid grid-cols-1 items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5 sm:grid-cols-[auto_165px_1fr_auto]"
                >
                  <span className="inline-flex h-[26px] items-center justify-center rounded-[3px] border border-brand/25 bg-brand-subtle px-2 font-mono text-[11px] font-semibold tabular-nums text-brand">
                    {tr(`Bước ${idx + 1}`, `Step ${idx + 1}`)}
                  </span>

                  <select
                    value={step.requiredRoleCode}
                    onChange={(e) =>
                      updateStep(step.key, { requiredRoleCode: e.target.value })
                    }
                    aria-label={tr(`Vai trò bước ${idx + 1}`, `Role for step ${idx + 1}`)}
                    className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] text-ink focus:border-brand focus:outline-none"
                  >
                    {roleOptions.map((role) => (
                      <option key={role.code} value={role.code}>
                        {role.code}
                      </option>
                    ))}
                  </select>

                  <input
                    type="text"
                    value={step.stepLabel}
                    onChange={(e) => updateStep(step.key, { stepLabel: e.target.value })}
                    placeholder={tr('Nhãn mô tả bước duyệt...', 'Step label...')}
                    className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12px] text-ink focus:border-brand focus:outline-none"
                  />

                  <div className="flex items-center justify-end gap-0.5">
                    <button
                      type="button"
                      disabled={idx === 0}
                      onClick={() => moveStep(idx, -1)}
                      className="rounded-[3px] p-1 text-ink-muted hover:bg-surface-muted hover:text-ink disabled:opacity-30"
                      title={tr('Đẩy lên', 'Move up')}
                    >
                      <ArrowUp className="h-3.5 w-3.5" strokeWidth={1.7} />
                    </button>
                    <button
                      type="button"
                      disabled={idx === steps.length - 1}
                      onClick={() => moveStep(idx, 1)}
                      className="rounded-[3px] p-1 text-ink-muted hover:bg-surface-muted hover:text-ink disabled:opacity-30"
                      title={tr('Đẩy xuống', 'Move down')}
                    >
                      <ArrowDown className="h-3.5 w-3.5" strokeWidth={1.7} />
                    </button>
                    <button
                      type="button"
                      disabled={steps.length <= 1}
                      onClick={() => removeStep(step.key)}
                      className="rounded-[3px] p-1 text-ink-muted hover:bg-[#fef2f2] hover:text-status-danger disabled:opacity-30"
                      title={tr('Xóa bước', 'Remove step')}
                    >
                      <Trash2 className="h-3.5 w-3.5" strokeWidth={1.7} />
                    </button>
                  </div>
                </div>
              ))}
            </div>

            {/* Live Chain Preview */}
            <div className="flex flex-wrap items-center gap-1.5 border-t border-border pt-2.5 text-[11px]">
              <span className="font-medium text-ink-muted">{tr('Xem trước:', 'Preview:')}</span>
              {steps.map((step, idx) => (
                <Fragment key={`preview-${step.key}`}>
                  {idx > 0 && (
                    <ArrowRight className="h-3 w-3 shrink-0 text-ink-muted" strokeWidth={1.8} />
                  )}
                  <span className="inline-flex items-center gap-1 rounded-[3px] border border-border bg-surface px-2 py-0.5 font-medium text-ink">
                    <span className="font-mono text-[10px] font-semibold text-brand">
                      {idx + 1}
                    </span>
                    {step.requiredRoleCode}
                  </span>
                </Fragment>
              ))}
            </div>
          </div>
        </form>
      </SlideOverDrawer>
    </div>
  )
}
