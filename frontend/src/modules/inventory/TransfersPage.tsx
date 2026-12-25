import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Plus, Trash2 } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import {
  inventoryApi,
  type SaveTransferRequest,
  type StockTransferDto,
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

interface TransferFormLine {
  productId: string
  qty: string
}

function emptyTransferLine(): TransferFormLine {
  return { productId: '', qty: '1' }
}

export function TransfersPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [target, setTarget] = useState<StockTransferDto | null>(null)

  const [drawerOpen, setDrawerOpen] = useState(false)
  const [fromWarehouseId, setFromWarehouseId] = useState('')
  const [toWarehouseId, setToWarehouseId] = useState('')
  const [transferDate, setTransferDate] = useState(() => dayjs().format('YYYY-MM-DD'))
  const [notes, setNotes] = useState('')
  const [lines, setLines] = useState<TransferFormLine[]>([emptyTransferLine()])
  const [formError, setFormError] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['inventory', 'transfers', { page, size }],
    queryFn: () => inventoryApi.listTransfers({ page, size }),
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
    setFromWarehouseId('')
    setToWarehouseId('')
    setTransferDate(dayjs().format('YYYY-MM-DD'))
    setNotes('')
    setLines([emptyTransferLine()])
    setFormError(null)
  }

  const createMutation = useMutation({
    mutationFn: (payload: SaveTransferRequest) => inventoryApi.createTransfer(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['inventory'] })
      setDrawerOpen(false)
      resetForm()
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const completeMutation = useMutation({
    mutationFn: (id: string) => inventoryApi.completeTransfer(id),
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
    if (!fromWarehouseId || !toWarehouseId) {
      setFormError(
        tr('Vui lòng chọn kho xuất và kho nhận.', 'Please select source and destination warehouses.'),
      )
      return
    }
    if (fromWarehouseId === toWarehouseId) {
      setFormError(
        tr(
          'Kho xuất và kho nhận phải khác nhau.',
          'Source and destination warehouses must be different.',
        ),
      )
      return
    }
    if (!transferDate) {
      setFormError(tr('Vui lòng chọn ngày chuyển kho.', 'Please select a transfer date.'))
      return
    }
    const seen = new Set<string>()
    const payloadLines: SaveTransferRequest['lines'] = []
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
            'Mỗi sản phẩm chỉ được xuất hiện một lần trong phiếu chuyển kho.',
            'Each product may appear only once in a transfer.',
          ),
        )
        return
      }
      seen.add(line.productId)
      const qty = Number(line.qty)
      if (!Number.isFinite(qty) || qty <= 0) {
        setFormError(
          tr('Số lượng chuyển phải lớn hơn 0.', 'Transfer quantity must be greater than zero.'),
        )
        return
      }
      payloadLines.push({ productId: line.productId, qty })
    }

    createMutation.mutate({
      fromWarehouseId,
      toWarehouseId,
      transferDate,
      notes: notes.trim() || undefined,
      lines: payloadLines,
    })
  }

  const columns = useMemo<ColumnDef<StockTransferDto>[]>(
    () => [
      {
        accessorKey: 'transferNo',
        header: 'Transfer No.',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.transferNo}
          </span>
        ),
        meta: { minWidth: 135 },
      },
      {
        accessorKey: 'fromWarehouseCode',
        header: 'From',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.fromWarehouseCode}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'toWarehouseCode',
        header: 'To',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.toWarehouseCode}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'transferDate',
        header: 'Date',
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.transferDate}
          </span>
        ),
        meta: { minWidth: 110 },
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
            <PermissionGate permission="inventory:transfer:write">
              <Button size="xs" variant="primary" onClick={() => setTarget(row.original)}>
                {tr('Hoàn tất', 'Complete')}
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
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Chuyển kho nội bộ', 'Stock Transfers')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr('Luân chuyển hàng hóa giữa các kho theo đúng giá vốn bình quân kho xuất.', 'Move stock between warehouses at source Moving Average Cost.')}
          </p>
        </div>

        <PermissionGate permission="inventory:transfer:write">
          <Button variant="primary" onClick={handleOpenCreate}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo phiếu chuyển kho', 'New Transfer')}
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
        emptyTitle={tr('Chưa có phiếu chuyển kho nào.', 'No transfers found.')}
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
        title={tr('Tạo phiếu chuyển kho nội bộ', 'New Stock Transfer')}
        subtitle={tr(
          'Tạo phiếu chuyển kho nháp (DRAFT) giữa hai kho khác nhau.',
          'Create a DRAFT transfer between two distinct warehouses.',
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
                {tr('Kho xuất', 'From Warehouse')} <span className="text-status-danger">*</span>
              </label>
              <select
                value={fromWarehouseId}
                onChange={(e) => setFromWarehouseId(e.target.value)}
                disabled={warehousesQuery.isLoading}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none disabled:bg-canvas"
              >
                <option value="">
                  {warehousesQuery.isLoading
                    ? tr('Đang tải kho...', 'Loading warehouses...')
                    : tr('Chọn kho xuất...', 'Select source warehouse...')}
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
                {tr('Kho nhận', 'To Warehouse')} <span className="text-status-danger">*</span>
              </label>
              <select
                value={toWarehouseId}
                onChange={(e) => setToWarehouseId(e.target.value)}
                disabled={warehousesQuery.isLoading}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none disabled:bg-canvas"
              >
                <option value="">
                  {warehousesQuery.isLoading
                    ? tr('Đang tải kho...', 'Loading warehouses...')
                    : tr('Chọn kho nhận...', 'Select destination warehouse...')}
                </option>
                {warehouses.map((w) => (
                  <option key={w.id} value={w.id} disabled={w.id === fromWarehouseId}>
                    {w.code} — {w.name}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Ngày chuyển kho', 'Transfer Date')} <span className="text-status-danger">*</span>
              </label>
              <input
                type="date"
                value={transferDate}
                onChange={(e) => setTransferDate(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums focus:border-brand focus:outline-none"
              />
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Ghi chú', 'Notes')}
              </label>
              <input
                type="text"
                maxLength={255}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder={tr('Lý do luân chuyển nội bộ...', 'Transfer reason or remark...')}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
              />
            </div>
          </div>

          <div className="space-y-2 border-t border-border pt-3">
            <div className="flex items-center justify-between">
              <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
                {tr(`Dòng hàng chuyển (${lines.length})`, `Transfer Lines (${lines.length})`)}
              </span>
              <Button
                size="xs"
                variant="secondary"
                onClick={() => setLines((prev) => [...prev, emptyTransferLine()])}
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
                  <input
                    type="number"
                    min={0.0001}
                    step="any"
                    value={line.qty}
                    onChange={(e) =>
                      setLines((prev) =>
                        prev.map((row, i) => (i === idx ? { ...row, qty: e.target.value } : row)),
                      )
                    }
                    aria-label={tr('Số lượng chuyển', 'Transfer quantity')}
                    className="h-[32px] w-[100px] rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                  />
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
          </div>
        </div>
      </SlideOverDrawer>

      <ConfirmActionDialog
        open={Boolean(target)}
        title={tr(`Hoàn tất phiếu chuyển kho ${target?.transferNo}?`, `Complete Transfer ${target?.transferNo}?`)}
        impactSummary={tr(
          `Chuyển hàng từ kho ${target?.fromWarehouseCode} sang kho ${target?.toWarehouseCode} và cập nhật thẻ kho hai bên trong cùng một giao dịch.`,
          `Moves stock from ${target?.fromWarehouseCode} to ${target?.toWarehouseCode} and updates both warehouse ledgers atomically.`,
        )}
        confirmLabel={tr('Hoàn tất chuyển kho', 'Complete Transfer')}
        tone="primary"
        loading={completeMutation.isPending}
        onCancel={() => setTarget(null)}
        onConfirm={() => {
          if (target) completeMutation.mutate(target.id)
        }}
      />
    </div>
  )
}
