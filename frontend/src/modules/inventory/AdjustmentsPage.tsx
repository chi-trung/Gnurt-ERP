import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Plus, Trash2 } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import {
  inventoryApi,
  type SaveAdjustmentRequest,
  type StockAdjustmentDto,
} from '@/api/inventoryApi'
import { masterdataApi } from '@/api/masterdataApi'
import {
  ConfirmActionDialog,
  DataTable,
  PermissionGate,
  SlideOverDrawer,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

interface AdjustmentFormLine {
  productId: string
  countedQty: string
}

function emptyAdjustmentLine(): AdjustmentFormLine {
  return { productId: '', countedQty: '0' }
}

export function AdjustmentsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [target, setTarget] = useState<{
    row: StockAdjustmentDto
    mode: 'approve' | 'reject'
  } | null>(null)

  const [drawerOpen, setDrawerOpen] = useState(false)
  const [warehouseId, setWarehouseId] = useState('')
  const [adjustmentDate, setAdjustmentDate] = useState(() => dayjs().format('YYYY-MM-DD'))
  const [reason, setReason] = useState('')
  const [lines, setLines] = useState<AdjustmentFormLine[]>([emptyAdjustmentLine()])
  const [formError, setFormError] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['inventory', 'adjustments', { page, size }],
    queryFn: () => inventoryApi.listAdjustments({ page, size }),
    retry: false,
  })

  const warehousesQuery = useQuery({
    queryKey: ['masterdata', 'warehouses'],
    queryFn: () => masterdataApi.listWarehouses(),
    enabled: drawerOpen,
    retry: false,
  })

  const productsQuery = useQuery({
    queryKey: ['masterdata', 'products', 'active-options'],
    queryFn: () => masterdataApi.listProducts({ page: 0, size: 200, isActive: true }),
    enabled: drawerOpen,
    retry: false,
  })

  const warehouses = (warehousesQuery.data ?? []).filter((w) => w.isActive)
  const products = productsQuery.data?.items ?? []

  const resetForm = () => {
    setWarehouseId('')
    setAdjustmentDate(dayjs().format('YYYY-MM-DD'))
    setReason('')
    setLines([emptyAdjustmentLine()])
    setFormError(null)
  }

  const createMutation = useMutation({
    mutationFn: (payload: SaveAdjustmentRequest) => inventoryApi.createAdjustment(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['inventory'] })
      setDrawerOpen(false)
      resetForm()
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const mutation = useMutation({
    mutationFn: async ({
      id,
      mode,
      reason: actionReason,
    }: {
      id: string
      mode: 'approve' | 'reject'
      reason?: string
    }) =>
      mode === 'approve'
        ? inventoryApi.approveAdjustment(id, actionReason)
        : inventoryApi.rejectAdjustment(id, actionReason ?? ''),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['inventory'] })
      setTarget(null)
    },
  })

  const handleOpenCreate = () => {
    resetForm()
    setDrawerOpen(true)
  }

  const handleSubmit = () => {
    setFormError(null)
    if (!warehouseId) {
      setFormError(tr('Vui lòng chọn kho kiểm kê.', 'Please select a warehouse.'))
      return
    }
    if (!adjustmentDate) {
      setFormError(tr('Vui lòng chọn ngày điều chỉnh.', 'Please select an adjustment date.'))
      return
    }
    if (!reason.trim()) {
      setFormError(
        tr(
          'Vui lòng nhập lý do điều chỉnh kho (bắt buộc).',
          'A non-empty reason is required for a stock adjustment.',
        ),
      )
      return
    }
    const seen = new Set<string>()
    const payloadLines: SaveAdjustmentRequest['lines'] = []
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
            'Mỗi sản phẩm chỉ được xuất hiện một lần trong phiếu điều chỉnh.',
            'Each product may appear only once in an adjustment.',
          ),
        )
        return
      }
      seen.add(line.productId)
      const countedQty = Number(line.countedQty)
      if (line.countedQty === '' || !Number.isFinite(countedQty) || countedQty < 0) {
        setFormError(
          tr(
            'Số lượng kiểm đếm thực tế phải >= 0.',
            'Counted quantity must be greater than or equal to 0.',
          ),
        )
        return
      }
      payloadLines.push({ productId: line.productId, countedQty })
    }

    createMutation.mutate({
      warehouseId,
      adjustmentDate,
      reason: reason.trim(),
      lines: payloadLines,
    })
  }

  const columns = useMemo<ColumnDef<StockAdjustmentDto>[]>(
    () => [
      {
        accessorKey: 'adjustmentNo',
        header: 'Adjustment No.',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.adjustmentNo}
          </span>
        ),
        meta: { minWidth: 140 },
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
        accessorKey: 'adjustmentDate',
        header: 'Date',
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.adjustmentDate}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'reason',
        header: 'Reason',
        cell: ({ row }) => (
          <span className="block max-w-[260px] truncate text-ink" title={row.original.reason}>
            {row.original.reason}
          </span>
        ),
        meta: { minWidth: 200 },
      },
      {
        accessorKey: 'status',
        header: 'Status',
        cell: ({ row }) => <StatusIndicator status={row.original.status} />,
        meta: { minWidth: 140 },
      },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 140, align: 'right' },
        cell: ({ row }) =>
          row.original.status === 'PENDING_APPROVAL' ? (
            <PermissionGate permission="inventory:adjustment:approve">
              <div className="flex items-center justify-end gap-1">
                <Button
                  size="xs"
                  variant="dangerOutline"
                  onClick={() => setTarget({ row: row.original, mode: 'reject' })}
                >
                  {tr('Từ chối', 'Reject')}
                </Button>
                <Button
                  size="xs"
                  variant="primary"
                  onClick={() => setTarget({ row: row.original, mode: 'approve' })}
                >
                  {tr('Phê duyệt', 'Approve')}
                </Button>
              </div>
            </PermissionGate>
          ) : null,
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
            {tr('Kiểm kê & điều chỉnh kho', 'Stock Adjustments')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr('Đối chiếu số lượng thực tế với hệ thống và tự động hạch toán chênh lệch thừa/thiếu.', 'Reconcile physical counts and post variance gain/loss entries.')}
          </p>
        </div>

        <PermissionGate permission="inventory:adjustment:write">
          <Button variant="primary" onClick={handleOpenCreate}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo phiếu điều chỉnh', 'New Adjustment')}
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
        emptyTitle={tr('Chưa có phiếu điều chỉnh nào.', 'No adjustments found.')}
        pagination={{
          page,
          size,
          totalElements: query.data?.totalElements ?? 0,
          totalPages: query.data?.totalPages ?? 1,
          onPageChange: setPage,
          onPageSizeChange: (s) => { setSize(s); setPage(0) },
        }}
      />

      <SlideOverDrawer
        open={drawerOpen}
        size="lg"
        title={tr('Tạo phiếu kiểm kê & điều chỉnh kho', 'New Stock Adjustment')}
        subtitle={tr(
          'Nhập số lượng kiểm đếm thực tế và lý do bắt buộc để lập phiếu nháp (DRAFT).',
          'Enter physical counted quantities and a mandatory reason to create a DRAFT adjustment.',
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
            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Kho kiểm kê', 'Warehouse')} <span className="text-status-danger">*</span>
              </label>
              <select
                value={warehouseId}
                onChange={(e) => setWarehouseId(e.target.value)}
                disabled={warehousesQuery.isLoading}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none disabled:bg-canvas"
              >
                <option value="">
                  {warehousesQuery.isLoading
                    ? tr('Đang tải kho...', 'Loading warehouses...')
                    : tr('Chọn kho...', 'Select warehouse...')}
                </option>
                {warehouses.map((w) => (
                  <option key={w.id} value={w.id}>
                    {w.code} — {w.name}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Ngày điều chỉnh', 'Adjustment Date')} <span className="text-status-danger">*</span>
              </label>
              <input
                type="date"
                value={adjustmentDate}
                onChange={(e) => setAdjustmentDate(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums focus:border-brand focus:outline-none"
              />
            </div>

            <div className="sm:col-span-2">
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Lý do điều chỉnh', 'Reason')} <span className="text-status-danger">*</span>
              </label>
              <textarea
                rows={2}
                maxLength={255}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                placeholder={tr(
                  'VD: Kiểm kê định kỳ quý 4, hao hụt hư hỏng...',
                  'e.g. Quarterly cycle count variance, damaged goods...',
                )}
                className="w-full rounded-[3px] border border-border-strong bg-surface px-2.5 py-2 text-[12.5px] focus:border-brand focus:outline-none"
              />
            </div>
          </div>

          <div className="space-y-2 border-t border-border pt-3">
            <div className="flex items-center justify-between">
              <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
                {tr(`Dòng kiểm đếm (${lines.length})`, `Adjustment Lines (${lines.length})`)}
              </span>
              <Button
                size="xs"
                variant="secondary"
                onClick={() => setLines((prev) => [...prev, emptyAdjustmentLine()])}
              >
                <Plus className="h-3 w-3" strokeWidth={1.8} />
                {tr('Thêm dòng', 'Add Line')}
              </Button>
            </div>

            <div className="space-y-2">
              {lines.map((line, idx) => (
                <div
                  key={idx}
                  className="flex items-center gap-2 rounded-[4px] border border-border bg-canvas/40 p-2"
                >
                  <select
                    value={line.productId}
                    onChange={(e) =>
                      setLines((prev) =>
                        prev.map((row, i) =>
                          i === idx ? { ...row, productId: e.target.value } : row,
                        ),
                      )
                    }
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
                  <div className="w-[120px] shrink-0">
                    <input
                      type="number"
                      min={0}
                      step="any"
                      value={line.countedQty}
                      onChange={(e) =>
                        setLines((prev) =>
                          prev.map((row, i) =>
                            i === idx ? { ...row, countedQty: e.target.value } : row,
                          ),
                        )
                      }
                      aria-label={tr('Số lượng thực tế', 'Counted quantity')}
                      placeholder={tr('SL thực tế', 'Counted')}
                      className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                    />
                  </div>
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
              ))}
            </div>
            <p className="text-[11px] text-ink-muted">
              {tr(
                'Hệ thống sẽ tự động chụp tồn sổ sách và tính chênh lệch khi gửi phê duyệt.',
                'System quantity and variance are snapshotted automatically upon submission.',
              )}
            </p>
          </div>
        </div>
      </SlideOverDrawer>

      <ConfirmActionDialog
        open={Boolean(target)}
        title={
          target?.mode === 'approve'
            ? tr(`Phê duyệt phiếu điều chỉnh ${target.row.adjustmentNo}?`, `Approve Adjustment ${target.row.adjustmentNo}?`)
            : tr(`Từ chối phiếu điều chỉnh ${target?.row.adjustmentNo}?`, `Reject Adjustment ${target?.row.adjustmentNo}?`)
        }
        impactSummary={
          target?.mode === 'approve'
            ? tr(
                'Ghi nhận điều chỉnh tồn kho bất biến và tự động hạch toán bút toán chênh lệch thừa/thiếu.',
                'Posts immutable stock variance adjustments and gain/loss Journal Entry.',
              )
            : tr(
                'Phiếu điều chỉnh chuyển về trạng thái Từ chối kèm lý do đã ghi nhận.',
                'Adjustment returns to Rejected state with your reason logged.',
              )
        }
        confirmLabel={target?.mode === 'approve' ? tr('Phê duyệt', 'Approve') : tr('Từ chối', 'Reject')}
        tone={target?.mode === 'reject' ? 'danger' : 'primary'}
        reasonRequired
        loading={mutation.isPending}
        onCancel={() => setTarget(null)}
        onConfirm={({ reason: actionReason }) => {
          if (!target) return
          mutation.mutate({ id: target.row.id, mode: target.mode, reason: actionReason })
        }}
      />
    </div>
  )
}
