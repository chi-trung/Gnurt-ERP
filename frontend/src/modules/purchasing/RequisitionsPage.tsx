import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Check, Plus, RotateCcw, Search, Trash2, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi } from '@/api/masterdataApi'
import {
  purchasingApi,
  type PurchaseRequisitionDto,
  type SaveRequisitionRequest,
} from '@/api/purchasingApi'
import {
  BulkActionBar,
  ConfirmActionDialog,
  CurrencyText,
  DataTable,
  PermissionGate,
  SlideOverDrawer,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { useAuthStore } from '@/stores/authStore'

interface PrFormLine {
  productId: string
  qty: string
  estimatedPrice: string
  notes: string
}

function emptyPrLine(): PrFormLine {
  return { productId: '', qty: '1', estimatedPrice: '0', notes: '' }
}

export function RequisitionsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const user = useAuthStore((s) => s.user)
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [bulkMode, setBulkMode] = useState<'approve' | 'reject' | null>(null)

  const [drawerOpen, setDrawerOpen] = useState(false)
  const [departmentId, setDepartmentId] = useState('')
  const [requestDate, setRequestDate] = useState(() => dayjs().format('YYYY-MM-DD'))
  const [neededDate, setNeededDate] = useState('')
  const [notes, setNotes] = useState('')
  const [lines, setLines] = useState<PrFormLine[]>([emptyPrLine()])
  const [formError, setFormError] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['purchasing', 'requisitions', { page, size, search, status }],
    queryFn: () =>
      purchasingApi.listRequisitions({
        page,
        size,
        search: search.trim() || undefined,
        status: status || undefined,
      }),
    retry: false,
  })

  const departmentsQuery = useQuery({
    queryKey: ['masterdata', 'departments'],
    queryFn: () => purchasingApi.listDepartments(),
    enabled: drawerOpen,
    retry: false,
  })

  const productsQuery = useQuery({
    queryKey: ['masterdata', 'products', 'active-options'],
    queryFn: () => masterdataApi.listProducts({ page: 0, size: 200, isActive: true }),
    enabled: drawerOpen,
    retry: false,
  })

  const departments = (departmentsQuery.data ?? []).filter((d) => d.isActive)
  const products = productsQuery.data?.items ?? []

  const resetForm = () => {
    setDepartmentId('')
    setRequestDate(dayjs().format('YYYY-MM-DD'))
    setNeededDate('')
    setNotes('')
    setLines([emptyPrLine()])
    setFormError(null)
  }

  const createMutation = useMutation({
    mutationFn: (payload: SaveRequisitionRequest) => purchasingApi.createRequisition(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'requisitions'] })
      setDrawerOpen(false)
      resetForm()
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const items = query.data?.items ?? []
  const selectedRows = items.filter((r) => Boolean(rowSelection[r.id]))
  const eligibleRows = selectedRows.filter((r) => r.status === 'PENDING_APPROVAL')
  const eligibleCount = eligibleRows.length
  const skippedCount = selectedRows.length - eligibleCount

  const bulkMutation = useMutation({
    mutationFn: async ({ mode, reason }: { mode: 'approve' | 'reject'; reason?: string }) => {
      await Promise.allSettled(
        eligibleRows.map((pr) =>
          mode === 'approve'
            ? purchasingApi.approveRequisition(pr.id)
            : purchasingApi.rejectRequisition(pr.id, reason ?? ''),
        ),
      )
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'requisitions'] })
      setBulkMode(null)
      setRowSelection({})
    },
  })

  const estimatedTotal = useMemo(
    () =>
      lines.reduce((sum, line) => {
        const qty = Number(line.qty) || 0
        const price = Number(line.estimatedPrice) || 0
        return sum + qty * price
      }, 0),
    [lines],
  )

  const handleOpenCreate = () => {
    resetForm()
    setDrawerOpen(true)
  }

  const handleUpdateLine = (idx: number, patch: Partial<PrFormLine>) => {
    setLines((prev) => prev.map((row, i) => (i === idx ? { ...row, ...patch } : row)))
  }

  const handleSubmit = () => {
    setFormError(null)
    if (!requestDate) {
      setFormError(tr('Vui lòng chọn ngày yêu cầu.', 'Please select a request date.'))
      return
    }
    if (neededDate && neededDate < requestDate) {
      setFormError(
        tr(
          'Ngày cần hàng phải lớn hơn hoặc bằng ngày yêu cầu.',
          'Needed date must be on or after the request date.',
        ),
      )
      return
    }
    if (lines.length === 0) {
      setFormError(tr('Cần ít nhất một dòng hàng hóa.', 'At least one line item is required.'))
      return
    }
    const seen = new Set<string>()
    const payloadLines: SaveRequisitionRequest['lines'] = []
    for (const line of lines) {
      if (!line.productId) {
        setFormError(
          tr('Vui lòng chọn sản phẩm cho tất cả các dòng.', 'Please select a product for every line.'),
        )
        return
      }
      if (seen.has(line.productId)) {
        setFormError(
          tr(
            'Mỗi sản phẩm chỉ được xuất hiện một lần trong yêu cầu mua.',
            'Each product may appear only once in a requisition.',
          ),
        )
        return
      }
      seen.add(line.productId)
      const qty = Number(line.qty)
      const price = Number(line.estimatedPrice || '0')
      if (!Number.isFinite(qty) || qty <= 0) {
        setFormError(
          tr('Số lượng yêu cầu phải lớn hơn 0.', 'Quantity must be greater than zero.'),
        )
        return
      }
      if (!Number.isFinite(price) || price < 0) {
        setFormError(tr('Đơn giá dự kiến phải >= 0.', 'Estimated unit price must be >= 0.'))
        return
      }
      payloadLines.push({
        productId: line.productId,
        qty,
        estimatedPrice: price,
        notes: line.notes.trim() || undefined,
      })
    }

    const selectedDept = departments.find((d) => d.id === departmentId)
    const branchId = selectedDept?.branchId ?? user?.branchId ?? undefined

    createMutation.mutate({
      branchId,
      requestDate,
      neededDate: neededDate || undefined,
      notes: notes.trim() || undefined,
      lines: payloadLines,
    })
  }

  const columns = useMemo<ColumnDef<PurchaseRequisitionDto>[]>(
    () => [
      {
        id: 'select',
        header: ({ table }) => (
          <input
            type="checkbox"
            checked={table.getIsAllPageRowsSelected()}
            onChange={table.getToggleAllPageRowsSelectedHandler()}
            aria-label={tr('Chọn tất cả yêu cầu mua', 'Select all requisitions')}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        cell: ({ row }) => (
          <input
            type="checkbox"
            checked={row.getIsSelected()}
            onChange={row.getToggleSelectedHandler()}
            aria-label={tr(`Chọn ${row.original.prNo}`, `Select ${row.original.prNo}`)}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      {
        accessorKey: 'prNo',
        header: 'PR No.',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.prNo}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'requesterName',
        header: 'Requester',
        cell: ({ row }) => <span className="text-ink">{row.original.requesterName}</span>,
        meta: { minWidth: 160 },
      },
      {
        accessorKey: 'branchCode',
        header: 'Branch',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.branchCode}
          </span>
        ),
        meta: { minWidth: 96 },
      },
      {
        accessorKey: 'neededDate',
        header: 'Needed Date',
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.neededDate}
          </span>
        ),
        meta: { minWidth: 115 },
      },
      {
        accessorKey: 'totalEstimatedAmount',
        header: 'Est. Total (VND)',
        cell: ({ row }) => <CurrencyText value={row.original.totalEstimatedAmount} />,
        meta: { minWidth: 140, align: 'right' },
      },
      {
        accessorKey: 'status',
        header: 'Status',
        cell: ({ row }) => <StatusIndicator status={row.original.status} />,
        meta: { minWidth: 150 },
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
            {tr('Yêu cầu mua hàng', 'Purchase Requisitions')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Đề xuất nhập hàng nội bộ trước khi lập đơn đặt mua gửi nhà cung cấp.',
              'Internal requests to buy inventory prior to issuing Purchase Orders.',
            )}
          </p>
        </div>

        <PermissionGate permission="purchasing:pr:write">
          <Button variant="primary" onClick={handleOpenCreate}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo yêu cầu mua', 'New Requisition')}
          </Button>
        </PermissionGate>
      </div>

      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <div className="relative min-w-[200px] flex-1 sm:max-w-[300px]">
          <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted" strokeWidth={1.7} />
          <input
            type="text"
            value={search}
            onChange={(e) => {
              setSearch(e.target.value)
              setPage(0)
            }}
            placeholder={tr('Tìm số yêu cầu hoặc người gửi...', 'Search PR number or requester...')}
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
          />
        </div>
        <select
          value={status}
          onChange={(e) => {
            setStatus(e.target.value)
            setPage(0)
          }}
          aria-label={tr('Lọc theo trạng thái', 'Filter by status')}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
        >
          <option value="">{tr('Tất cả trạng thái', 'All statuses')}</option>
          <option value="DRAFT">{tr('Nháp', 'Draft')}</option>
          <option value="PENDING_APPROVAL">{tr('Chờ duyệt', 'Pending Approval')}</option>
          <option value="APPROVED">{tr('Đã duyệt', 'Approved')}</option>
          <option value="CONVERTED_TO_PO">{tr('Đã chuyển đơn mua', 'Converted to PO')}</option>
          <option value="REJECTED">{tr('Từ chối', 'Rejected')}</option>
        </select>
        {(search || status) && (
          <Button size="sm" variant="ghost" onClick={() => { setSearch(''); setStatus(''); setPage(0) }}>
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            {tr('Đặt lại', 'Reset')}
          </Button>
        )}
      </div>

      <BulkActionBar
        selectedCount={selectedRows.length}
        breakdownText={tr(
          `${eligibleCount} hợp lệ${skippedCount > 0 ? `, ${skippedCount} bỏ qua` : ''}`,
          `${eligibleCount} eligible${skippedCount > 0 ? `, ${skippedCount} skipped` : ''}`,
        )}
        onClear={() => setRowSelection({})}
        actions={
          <PermissionGate permission="purchasing:pr:approve">
            <Button size="xs" variant="primary" disabled={eligibleCount === 0} onClick={() => setBulkMode('approve')}>
              <Check className="h-3 w-3" strokeWidth={1.8} />
              {tr('Duyệt hàng loạt', 'Bulk Approve')}
            </Button>
            <Button size="xs" variant="dangerOutline" disabled={eligibleCount === 0} onClick={() => setBulkMode('reject')}>
              <X className="h-3 w-3" strokeWidth={1.8} />
              {tr('Từ chối hàng loạt', 'Bulk Reject')}
            </Button>
          </PermissionGate>
        }
      />

      <DataTable
        data={items}
        columns={columns}
        loading={query.isLoading}
        error={
          parsedError
            ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() }
            : null
        }
        emptyTitle={tr('Chưa có yêu cầu mua hàng nào.', 'No purchase requisitions found.')}
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{
          page,
          size,
          totalElements: query.data?.totalElements ?? 0,
          totalPages: query.data?.totalPages ?? 1,
          onPageChange: (p) => { setPage(p); setRowSelection({}) },
          onPageSizeChange: (s) => { setSize(s); setPage(0); setRowSelection({}) },
        }}
      />

      <SlideOverDrawer
        open={drawerOpen}
        size="lg"
        title={tr('Tạo yêu cầu mua hàng mới', 'New Purchase Requisition')}
        subtitle={tr(
          'Tạo yêu cầu mua nháp (DRAFT) cho bộ phận của bạn.',
          'Create a DRAFT internal requisition for your department.',
        )}
        onClose={() => {
          if (!createMutation.isPending) setDrawerOpen(false)
        }}
        footer={
          <>
            <Button
              variant="secondary"
              disabled={createMutation.isPending}
              onClick={() => setDrawerOpen(false)}
            >
              {tr('Hủy', 'Cancel')}
            </Button>
            <Button
              variant="primary"
              loading={createMutation.isPending}
              onClick={handleSubmit}
            >
              {tr('Lưu nháp', 'Save Draft')}
            </Button>
          </>
        }
      >
        <div className="space-y-4">
          {formError && (
            <div className="rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
              {formError}
            </div>
          )}

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="sm:col-span-2">
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Bộ phận đề xuất (Chi nhánh)', 'Department (Branch)')}
              </label>
              <select
                value={departmentId}
                onChange={(e) => setDepartmentId(e.target.value)}
                disabled={departmentsQuery.isLoading}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none disabled:bg-canvas"
              >
                <option value="">
                  {departmentsQuery.isLoading
                    ? tr('Đang tải bộ phận...', 'Loading departments...')
                    : user?.branchCode
                      ? tr(
                          `Mặc định chi nhánh (${user.branchCode})`,
                          `Default branch (${user.branchCode})`,
                        )
                      : tr('Chọn bộ phận...', 'Select department...')}
                </option>
                {departments.map((d) => (
                  <option key={d.id} value={d.id}>
                    {d.code} — {d.name} ({d.branchCode})
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Ngày yêu cầu', 'Request Date')} <span className="text-status-danger">*</span>
              </label>
              <input
                type="date"
                value={requestDate}
                onChange={(e) => setRequestDate(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums focus:border-brand focus:outline-none"
              />
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Ngày cần hàng', 'Needed Date')}
              </label>
              <input
                type="date"
                value={neededDate}
                onChange={(e) => setNeededDate(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums focus:border-brand focus:outline-none"
              />
            </div>

            <div className="sm:col-span-2">
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Ghi chú', 'Notes')}
              </label>
              <input
                type="text"
                maxLength={255}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder={tr('Mục đích sử dụng hoặc ghi chú giao hàng...', 'Purpose or delivery notes...')}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
              />
            </div>
          </div>

          <div className="space-y-2 border-t border-border pt-3">
            <div className="flex items-center justify-between">
              <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
                {tr(`Dòng hàng hóa (${lines.length})`, `Requisition Lines (${lines.length})`)}
              </span>
              <Button
                size="xs"
                variant="secondary"
                onClick={() => setLines((prev) => [...prev, emptyPrLine()])}
              >
                <Plus className="h-3 w-3" strokeWidth={1.8} />
                {tr('Thêm dòng', 'Add Line')}
              </Button>
            </div>

            <div className="space-y-2.5">
              {lines.map((line, idx) => (
                <div
                  key={idx}
                  className="grid grid-cols-1 gap-2 rounded-[4px] border border-border bg-canvas/40 p-2.5 sm:grid-cols-12"
                >
                  <div className="sm:col-span-12 flex items-center gap-2">
                    <select
                      value={line.productId}
                      onChange={(e) => {
                        const selected = products.find((p) => p.id === e.target.value)
                        handleUpdateLine(idx, {
                          productId: e.target.value,
                          estimatedPrice:
                            selected && Number(line.estimatedPrice) === 0 && selected.standardCost != null
                              ? String(Number(selected.standardCost))
                              : line.estimatedPrice,
                        })
                      }}
                      disabled={productsQuery.isLoading}
                      className="h-[32px] min-w-0 flex-1 rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] focus:border-brand focus:outline-none"
                    >
                      <option value="">
                        {productsQuery.isLoading
                          ? tr('Đang tải sản phẩm...', 'Loading products...')
                          : tr('Chọn sản phẩm...', 'Select product...')}
                      </option>
                      {products.map((p) => {
                        const taken = lines.some((l, i) => i !== idx && l.productId === p.id)
                        return (
                          <option key={p.id} value={p.id} disabled={taken}>
                            {p.sku} — {p.name} ({p.uomCode})
                          </option>
                        )
                      })}
                    </select>
                    <button
                      type="button"
                      disabled={lines.length <= 1}
                      onClick={() => setLines((prev) => prev.filter((_, i) => i !== idx))}
                      aria-label={tr('Xóa dòng', 'Remove line')}
                      className="rounded-[2px] p-1 text-ink-muted hover:bg-surface-muted hover:text-status-danger disabled:opacity-30"
                    >
                      <Trash2 className="h-3.5 w-3.5" strokeWidth={1.6} />
                    </button>
                  </div>

                  <div className="sm:col-span-3">
                    <label className="mb-0.5 block text-[10.5px] text-ink-muted">
                      {tr('Số lượng', 'Qty')} *
                    </label>
                    <input
                      type="number"
                      min={0.0001}
                      step="any"
                      value={line.qty}
                      onChange={(e) => handleUpdateLine(idx, { qty: e.target.value })}
                      className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                    />
                  </div>
                  <div className="sm:col-span-4">
                    <label className="mb-0.5 block text-[10.5px] text-ink-muted">
                      {tr('Giá dự kiến (VND)', 'Est. Price (VND)')}
                    </label>
                    <input
                      type="number"
                      min={0}
                      step="any"
                      value={line.estimatedPrice}
                      onChange={(e) => handleUpdateLine(idx, { estimatedPrice: e.target.value })}
                      className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                    />
                  </div>
                  <div className="sm:col-span-5">
                    <label className="mb-0.5 block text-[10.5px] text-ink-muted">
                      {tr('Ghi chú dòng', 'Line Notes')}
                    </label>
                    <input
                      type="text"
                      value={line.notes}
                      onChange={(e) => handleUpdateLine(idx, { notes: e.target.value })}
                      placeholder={tr('Tùy chọn...', 'Optional...')}
                      className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] focus:border-brand focus:outline-none"
                    />
                  </div>
                </div>
              ))}
            </div>

            <div className="flex items-center justify-between border-t border-border pt-2.5 text-[13px] font-semibold">
              <span className="text-ink-secondary">{tr('Tổng ước tính', 'Estimated Total')}</span>
              <CurrencyText value={estimatedTotal} />
            </div>
          </div>
        </div>
      </SlideOverDrawer>

      <ConfirmActionDialog
        open={bulkMode !== null}
        title={
          bulkMode === 'approve'
            ? tr(`Phê duyệt ${eligibleCount} yêu cầu mua?`, `Approve ${eligibleCount} PR(s)?`)
            : tr(`Từ chối ${eligibleCount} yêu cầu mua?`, `Reject ${eligibleCount} PR(s)?`)
        }
        impactSummary={
          bulkMode === 'approve'
            ? tr(
                'Các yêu cầu mua đã duyệt có thể chuyển đổi thành đơn đặt mua chính thức.',
                'Approved requisitions become eligible to convert into formal Purchase Orders.',
              )
            : tr(
                'Các yêu cầu mua bị từ chối sẽ trả về cho người gửi kèm lý do đã ghi nhận.',
                'Rejected requisitions return to the requester with your reason logged.',
              )
        }
        confirmLabel={bulkMode === 'approve' ? tr('Phê duyệt', 'Approve') : tr('Từ chối', 'Reject')}
        tone={bulkMode === 'reject' ? 'danger' : 'primary'}
        reasonRequired={bulkMode === 'reject'}
        reasonOptional={bulkMode === 'approve'}
        loading={bulkMutation.isPending}
        onCancel={() => setBulkMode(null)}
        onConfirm={({ reason }) => {
          if (!bulkMode) return
          bulkMutation.mutate({ mode: bulkMode, reason })
        }}
      />
    </div>
  )
}
