import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Plus } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { inventoryApi, type GrnDto, type SaveGrnRequest } from '@/api/inventoryApi'
import { purchasingApi } from '@/api/purchasingApi'
import {
  ConfirmActionDialog,
  DataTable,
  PermissionGate,
  SlideOverDrawer,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

interface GrnFormLine {
  poLineId: string
  sku: string
  productName: string
  orderedQty: number
  alreadyReceivedQty: number
  remainingQty: number
  selected: boolean
  receivedQty: string
}

export function GrnsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [target, setTarget] = useState<GrnDto | null>(null)

  const [drawerOpen, setDrawerOpen] = useState(false)
  const [poId, setPoId] = useState('')
  const [receiptDate, setReceiptDate] = useState(() => dayjs().format('YYYY-MM-DD'))
  const [notes, setNotes] = useState('')
  const [lines, setLines] = useState<GrnFormLine[]>([])
  const [loadingPoLines, setLoadingPoLines] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['inventory', 'grns', { page, size }],
    queryFn: () => inventoryApi.listGrns({ page, size }),
    retry: false,
  })

  const ordersQuery = useQuery({
    queryKey: ['purchasing', 'orders', 'grn-eligible-options'],
    queryFn: () => purchasingApi.listOrders({ page: 0, size: 100 }),
    enabled: drawerOpen,
    retry: false,
  })

  const eligibleOrders = useMemo(
    () =>
      (ordersQuery.data?.items ?? []).filter(
        (o) => o.status === 'APPROVED' || o.status === 'PARTIALLY_RECEIVED',
      ),
    [ordersQuery.data?.items],
  )

  const resetForm = () => {
    setPoId('')
    setReceiptDate(dayjs().format('YYYY-MM-DD'))
    setNotes('')
    setLines([])
    setFormError(null)
  }

  const createMutation = useMutation({
    mutationFn: (payload: SaveGrnRequest) => inventoryApi.createGrn(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['inventory'] })
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'orders'] })
      setDrawerOpen(false)
      resetForm()
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const confirmMutation = useMutation({
    mutationFn: (id: string) => inventoryApi.confirmGrn(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['inventory'] })
      setTarget(null)
    },
  })

  const handleOpenCreate = () => {
    resetForm()
    setDrawerOpen(true)
  }

  const handleSelectPo = async (nextPoId: string) => {
    setPoId(nextPoId)
    setFormError(null)
    setLines([])
    if (!nextPoId) return
    setLoadingPoLines(true)
    try {
      const detail = await purchasingApi.getOrder(nextPoId)
      const mapped: GrnFormLine[] = (detail.lines ?? [])
        .filter((l) => Boolean(l.id))
        .map((l) => {
          const ordered = Number(l.orderedQty)
          const received = Number(l.receivedQty ?? 0)
          const remaining = Math.max(0, ordered - received)
          return {
            poLineId: l.id!,
            sku: l.sku ?? '',
            productName: l.productName ?? '',
            orderedQty: ordered,
            alreadyReceivedQty: received,
            remainingQty: remaining,
            selected: remaining > 0,
            receivedQty: remaining > 0 ? String(remaining) : '0',
          }
        })
      setLines(mapped)
    } catch (err) {
      setFormError(extractApiErrorMessage(err).message)
    } finally {
      setLoadingPoLines(false)
    }
  }

  const handleSubmit = () => {
    setFormError(null)
    if (!poId) {
      setFormError(
        tr('Vui lòng chọn đơn đặt mua đã duyệt.', 'Please select an approved purchase order.'),
      )
      return
    }
    if (!receiptDate) {
      setFormError(tr('Vui lòng chọn ngày nhập kho.', 'Please select a receipt date.'))
      return
    }
    const chosen = lines.filter((l) => l.selected && l.remainingQty > 0)
    if (chosen.length === 0) {
      setFormError(
        tr(
          'Vui lòng chọn ít nhất một dòng hàng có số lượng cần nhận > 0.',
          'Select at least one PO line with remaining quantity to receive.',
        ),
      )
      return
    }
    const payloadLines: SaveGrnRequest['lines'] = []
    for (const line of chosen) {
      const qty = Number(line.receivedQty)
      if (!Number.isFinite(qty) || qty <= 0) {
        setFormError(
          tr(
            `Số lượng nhận của ${line.sku || line.productName} phải lớn hơn 0.`,
            `Received quantity for ${line.sku || line.productName} must be greater than zero.`,
          ),
        )
        return
      }
      if (qty > line.remainingQty) {
        setFormError(
          tr(
            `Số lượng nhận của ${line.sku || line.productName} (${qty}) vượt quá số lượng còn lại (${line.remainingQty}).`,
            `Received quantity for ${line.sku || line.productName} (${qty}) exceeds remaining quantity (${line.remainingQty}).`,
          ),
        )
        return
      }
      payloadLines.push({ poLineId: line.poLineId, receivedQty: qty })
    }

    createMutation.mutate({
      poId,
      receiptDate,
      notes: notes.trim() || undefined,
      lines: payloadLines,
    })
  }

  const columns = useMemo<ColumnDef<GrnDto>[]>(
    () => [
      {
        accessorKey: 'grnNo',
        header: 'GRN No.',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.grnNo}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'poNo',
        header: 'PO Ref',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">{row.original.poNo}</span>
        ),
        meta: { minWidth: 120 },
      },
      {
        accessorKey: 'supplierName',
        header: 'Supplier',
        cell: ({ row }) => (
          <span className="block max-w-[240px] truncate text-ink">{row.original.supplierName}</span>
        ),
        meta: { minWidth: 200 },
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
        accessorKey: 'receiptDate',
        header: 'Receipt Date',
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.receiptDate}
          </span>
        ),
        meta: { minWidth: 115 },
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
            <PermissionGate permission="inventory:grn:confirm">
              <Button size="xs" variant="primary" onClick={() => setTarget(row.original)}>
                {tr('Xác nhận', 'Confirm')}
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
            {tr('Phiếu nhập kho', 'Goods Receipt Notes')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Nhận hàng thực tế theo đơn đặt mua và tự động cập nhật giá vốn bình quân.',
              'Receive physical goods against approved POs and recalculate Moving Average Cost.',
            )}
          </p>
        </div>

        <PermissionGate permission="inventory:grn:write">
          <Button variant="primary" onClick={handleOpenCreate}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo phiếu nhập kho', 'New GRN')}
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
        emptyTitle={tr('Chưa có phiếu nhập kho nào.', 'No goods receipts found.')}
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
        title={tr('Tạo phiếu nhập kho mới', 'New Goods Receipt Note')}
        subtitle={tr(
          'Chọn đơn đặt mua đã duyệt hoặc đang nhận dở để lập phiếu nhập kho nháp (DRAFT).',
          'Select an APPROVED or PARTIALLY_RECEIVED PO to create a DRAFT GRN.',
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
                {tr('Đơn đặt mua (PO)', 'Purchase Order')} <span className="text-status-danger">*</span>
              </label>
              <select
                value={poId}
                onChange={(e) => { void handleSelectPo(e.target.value) }}
                disabled={ordersQuery.isLoading}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none disabled:bg-canvas"
              >
                <option value="">
                  {ordersQuery.isLoading
                    ? tr('Đang tải đơn đặt mua...', 'Loading purchase orders...')
                    : eligibleOrders.length === 0
                      ? tr(
                          'Không có PO nào ở trạng thái Đã duyệt / Nhận 1 phần',
                          'No APPROVED / PARTIALLY_RECEIVED POs available',
                        )
                      : tr('Chọn đơn đặt mua...', 'Select purchase order...')}
                </option>
                {eligibleOrders.map((o) => (
                  <option key={o.id} value={o.id}>
                    {o.poNo} — {o.supplierName} ({o.warehouseCode})
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Ngày nhập kho', 'Receipt Date')} <span className="text-status-danger">*</span>
              </label>
              <input
                type="date"
                value={receiptDate}
                onChange={(e) => setReceiptDate(e.target.value)}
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
                placeholder={tr('Số vận đơn / ghi chú giao nhận...', 'Delivery note / receiving remark...')}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
              />
            </div>
          </div>

          <div className="space-y-2 border-t border-border pt-3">
            <span className="block text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              {tr('Danh sách mặt hàng cần nhập', 'PO Lines to Receive')}
            </span>

            {loadingPoLines ? (
              <p className="py-4 text-center text-[12.5px] text-ink-muted">
                {tr('Đang tải dòng hàng từ đơn đặt mua...', 'Loading purchase order lines...')}
              </p>
            ) : !poId ? (
              <p className="rounded-[4px] border border-dashed border-border-strong px-3 py-4 text-center text-[12.5px] text-ink-muted">
                {tr(
                  'Chọn một đơn đặt mua ở trên để tải các dòng hàng cần nhập.',
                  'Select a Purchase Order above to load its receivable lines.',
                )}
              </p>
            ) : lines.length === 0 ? (
              <p className="py-4 text-center text-[12.5px] text-ink-muted">
                {tr('Đơn đặt mua này không có dòng hàng nào.', 'This purchase order has no lines.')}
              </p>
            ) : (
              <div className="erp-scroll overflow-x-auto rounded-[4px] border border-border">
                <table className="w-full border-collapse text-left text-[12px]">
                  <thead className="border-b border-border bg-canvas text-[10.5px] font-semibold uppercase tracking-wide text-ink-secondary">
                    <tr>
                      <th className="w-[34px] px-2 py-2 text-center" />
                      <th className="px-2.5 py-2">{tr('Sản phẩm', 'Product')}</th>
                      <th className="px-2.5 py-2 text-right">{tr('Còn lại', 'Remaining')}</th>
                      <th className="w-[115px] px-2.5 py-2 text-right">{tr('Thực nhận', 'Receive Qty')}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border">
                    {lines.map((line, idx) => (
                      <tr key={line.poLineId} className={line.remainingQty <= 0 ? 'opacity-50' : undefined}>
                        <td className="px-2 py-2 text-center">
                          <input
                            type="checkbox"
                            disabled={line.remainingQty <= 0}
                            checked={line.selected}
                            onChange={(e) =>
                              setLines((prev) =>
                                prev.map((row, i) =>
                                  i === idx ? { ...row, selected: e.target.checked } : row,
                                ),
                              )
                            }
                            aria-label={tr(`Chọn ${line.sku}`, `Select ${line.sku}`)}
                            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
                          />
                        </td>
                        <td className="px-2.5 py-2">
                          <div className="font-mono text-[11.5px] font-medium text-ink">
                            {line.sku}
                          </div>
                          <div className="truncate text-[11.5px] text-ink-secondary">
                            {line.productName}
                          </div>
                        </td>
                        <td className="px-2.5 py-2 text-right tabular-nums text-ink-secondary">
                          {line.remainingQty} / {line.orderedQty}
                        </td>
                        <td className="px-2.5 py-2">
                          <input
                            type="number"
                            min={0.0001}
                            max={line.remainingQty}
                            step="any"
                            disabled={!line.selected || line.remainingQty <= 0}
                            value={line.receivedQty}
                            onChange={(e) =>
                              setLines((prev) =>
                                prev.map((row, i) =>
                                  i === idx ? { ...row, receivedQty: e.target.value } : row,
                                ),
                              )
                            }
                            className="h-[28px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none disabled:bg-canvas"
                          />
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      </SlideOverDrawer>

      <ConfirmActionDialog
        open={Boolean(target)}
        title={tr(`Xác nhận phiếu nhập kho ${target?.grnNo}?`, `Confirm GRN ${target?.grnNo}?`)}
        impactSummary={tr(
          'Tăng tồn kho thực tế, tính lại giá vốn bình quân, ghi thẻ kho bất biến và hạch toán Nợ hàng tồn kho (1200) / Có hàng về chưa hóa đơn (2020).',
          'Increases on-hand stock, recalculates Moving Average Cost, appends immutable Stock Ledger IN movement, and posts DR 1200 Inventory / CR 2020 GRNI.',
        )}
        confirmLabel={tr('Xác nhận nhập kho', 'Confirm Receipt')}
        tone="primary"
        loading={confirmMutation.isPending}
        onCancel={() => setTarget(null)}
        onConfirm={() => {
          if (target) confirmMutation.mutate(target.id)
        }}
      />
    </div>
  )
}
