import { useEffect, useMemo, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import dayjs from 'dayjs'
import { ArrowLeft, Plus, Trash2 } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi } from '@/api/masterdataApi'
import {
  purchasingApi,
  type PurchaseOrderLineDto,
  type SavePurchaseOrderRequest,
} from '@/api/purchasingApi'
import {
  ConfirmActionDialog,
  CurrencyText,
  DocumentStepper,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { AttachmentsPanel } from '@/components/erp/AttachmentsPanel'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { cn } from '@/lib/utils'

function stepIndexFor(status: string): number {
  switch (status) {
    case 'DRAFT':
      return 0
    case 'PENDING_APPROVAL':
    case 'REJECTED':
      return 1
    case 'APPROVED':
    case 'PARTIALLY_RECEIVED':
      return 2
    case 'RECEIVED':
    case 'CLOSED':
      return 3
    default:
      return 0
  }
}

function emptyPoLine(defaultTaxRate: number): PurchaseOrderLineDto {
  return {
    productId: '',
    sku: '',
    productName: '',
    orderedQty: 1,
    unitPrice: 0,
    discountRate: 0,
    taxRate: defaultTaxRate,
  }
}

type ActionDialog = 'submit' | 'approve' | 'reject' | 'cancel' | null
type DetailTab = 'linked' | 'journal' | 'attachments' | 'audit'

export function PurchaseOrderFormPage() {
  const tr = useTr()
  const navigate = useNavigate()
  const poSteps = useMemo(
    () => [
      tr('Nháp', 'Draft'),
      tr('Chờ duyệt', 'Pending Approval'),
      tr('Đã duyệt', 'Approved'),
      tr('Đã nhập đủ', 'Received'),
    ],
    [tr],
  )
  const { id } = useParams<{ id: string }>()
  const isNew = !id || id === 'new'
  const queryClient = useQueryClient()

  const [supplierId, setSupplierId] = useState('')
  const [warehouseId, setWarehouseId] = useState('')
  const [orderDate, setOrderDate] = useState(() => dayjs().format('YYYY-MM-DD'))
  const [expectedDate, setExpectedDate] = useState('')
  const [lines, setLines] = useState<PurchaseOrderLineDto[]>([emptyPoLine(10)])
  const [notes, setNotes] = useState('')
  const [formError, setFormError] = useState<string | null>(null)
  const [saveSuccess, setSaveSuccess] = useState<string | null>(null)
  const [dialog, setDialog] = useState<ActionDialog>(null)
  const [tab, setTab] = useState<DetailTab>('linked')

  const poQuery = useQuery({
    queryKey: ['purchasing', 'orders', id],
    queryFn: () => purchasingApi.getOrder(id!),
    enabled: !isNew,
    retry: false,
  })

  const suppliersQuery = useQuery({
    queryKey: ['masterdata', 'suppliers', 'active-options'],
    queryFn: () => masterdataApi.listSuppliers({ page: 0, size: 200, isActive: true }),
    retry: false,
  })

  const warehousesQuery = useQuery({
    queryKey: ['masterdata', 'warehouses'],
    queryFn: () => masterdataApi.listWarehouses(),
    retry: false,
  })

  const productsQuery = useQuery({
    queryKey: ['masterdata', 'products', 'active-options'],
    queryFn: () => masterdataApi.listProducts({ page: 0, size: 200, isActive: true }),
    retry: false,
  })

  const taxesQuery = useQuery({
    queryKey: ['masterdata', 'taxes'],
    queryFn: () => masterdataApi.listTaxes(),
    retry: false,
  })

  const suppliers = suppliersQuery.data?.items ?? []
  const warehouses = (warehousesQuery.data ?? []).filter((w) => w.isActive)
  const products = productsQuery.data?.items ?? []
  const taxRates = useMemo(() => {
    const active = (taxesQuery.data ?? []).filter((t) => t.isActive && t.rate != null)
    if (active.length === 0) return [0, 5, 8, 10]
    return Array.from(new Set(active.map((t) => Number(t.rate)))).sort((a, b) => a - b)
  }, [taxesQuery.data])
  const defaultTaxRate = useMemo(() => {
    const def = (taxesQuery.data ?? []).find((t) => t.isActive && t.isDefault && t.rate != null)
    return def ? Number(def.rate) : (taxRates.includes(10) ? 10 : (taxRates[0] ?? 0))
  }, [taxesQuery.data, taxRates])

  const po = poQuery.data
  const status = po?.status ?? 'DRAFT'
  const isEditable = isNew || status === 'DRAFT' || status === 'REJECTED'

  useEffect(() => {
    if (!po || isNew) return
    setSupplierId(po.supplierId)
    setWarehouseId(po.warehouseId)
    setOrderDate(po.orderDate ?? dayjs().format('YYYY-MM-DD'))
    setExpectedDate(po.expectedDate ?? '')
    setNotes(po.notes ?? '')
    if (po.lines && po.lines.length > 0) {
      setLines(
        po.lines.map((l) => ({
          id: l.id,
          productId: l.productId,
          sku: l.sku,
          productName: l.productName,
          uomCode: l.uomCode,
          orderedQty: Number(l.orderedQty),
          receivedQty: l.receivedQty != null ? Number(l.receivedQty) : undefined,
          unitPrice: Number(l.unitPrice),
          discountRate: Number(l.discountRate),
          taxRate: Number(l.taxRate),
          lineTotal: l.lineTotal != null ? Number(l.lineTotal) : undefined,
        })),
      )
    }
  }, [po, isNew])

  useEffect(() => {
    if (isNew && !warehouseId && warehouses.length > 0) {
      setWarehouseId(warehouses[0].id)
    }
  }, [isNew, warehouseId, warehouses])

  const activeLines = isEditable ? lines : (po?.lines ?? lines)

  const totals = useMemo(() => {
    let subtotal = 0
    let discount = 0
    let tax = 0
    for (const line of activeLines) {
      const gross = Number(line.orderedQty) * Number(line.unitPrice)
      const disc = gross * (Number(line.discountRate) / 100)
      const net = gross - disc
      subtotal += gross
      discount += disc
      tax += net * (Number(line.taxRate) / 100)
    }
    return { subtotal, discount, tax, total: subtotal - discount + tax }
  }, [activeLines])

  const saveMutation = useMutation({
    mutationFn: (payload: SavePurchaseOrderRequest) =>
      isNew ? purchasingApi.createOrder(payload) : purchasingApi.updateOrder(id!, payload),
    onSuccess: (saved) => {
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'orders'] })
      setFormError(null)
      if (isNew) {
        navigate(`/purchasing/orders/${saved.id}`, { replace: true })
      } else {
        setSaveSuccess(tr('Đã lưu đơn mua nháp.', 'Draft purchase order saved.'))
      }
    },
    onError: (err) => {
      setSaveSuccess(null)
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const actionMutation = useMutation({
    mutationFn: async ({ mode, reason }: { mode: ActionDialog; reason?: string }) => {
      if (!id || isNew) return
      if (mode === 'submit') return purchasingApi.submitOrder(id)
      if (mode === 'approve') return purchasingApi.approveOrder(id, reason)
      if (mode === 'reject') return purchasingApi.rejectOrder(id, reason ?? '')
      if (mode === 'cancel') return purchasingApi.cancelOrder(id, reason ?? '')
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'orders'] })
      setFormError(null)
      setDialog(null)
    },
    onError: (err) => {
      setDialog(null)
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const updateLine = (idx: number, patch: Partial<PurchaseOrderLineDto>) => {
    setLines((prev) => prev.map((row, i) => (i === idx ? { ...row, ...patch } : row)))
  }

  const handleSaveDraft = () => {
    setFormError(null)
    setSaveSuccess(null)
    if (!supplierId) {
      setFormError(tr('Vui lòng chọn nhà cung cấp.', 'Please select a supplier.'))
      return
    }
    if (!warehouseId) {
      setFormError(tr('Vui lòng chọn kho nhập hàng.', 'Please select a receiving warehouse.'))
      return
    }
    if (!orderDate) {
      setFormError(tr('Vui lòng chọn ngày đặt hàng.', 'Please select an order date.'))
      return
    }
    if (expectedDate && expectedDate < orderDate) {
      setFormError(
        tr(
          'Ngày giao hàng dự kiến phải lớn hơn hoặc bằng ngày đặt hàng.',
          'Expected delivery date must be on or after the order date.',
        ),
      )
      return
    }
    if (lines.length === 0) {
      setFormError(tr('Cần ít nhất một dòng hàng hóa.', 'At least one order line is required.'))
      return
    }
    const seen = new Set<string>()
    const payloadLines: SavePurchaseOrderRequest['lines'] = []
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
            'Mỗi sản phẩm chỉ được xuất hiện một lần trong đơn mua.',
            'Each product may appear only once in a purchase order.',
          ),
        )
        return
      }
      seen.add(line.productId)
      if (!Number.isFinite(line.orderedQty) || line.orderedQty <= 0) {
        setFormError(tr('Số lượng đặt phải lớn hơn 0.', 'Ordered quantity must be greater than zero.'))
        return
      }
      if (!Number.isFinite(line.unitPrice) || line.unitPrice < 0) {
        setFormError(tr('Đơn giá phải >= 0.', 'Unit price must be >= 0.'))
        return
      }
      if (line.discountRate < 0 || line.discountRate > 100) {
        setFormError(tr('Chiết khấu phải từ 0% đến 100%.', 'Discount rate must be between 0% and 100%.'))
        return
      }
      if (line.taxRate < 0 || line.taxRate > 100) {
        setFormError(tr('Thuế GTGT phải từ 0% đến 100%.', 'Tax rate must be between 0% and 100%.'))
        return
      }
      payloadLines.push({
        productId: line.productId,
        orderedQty: line.orderedQty,
        unitPrice: line.unitPrice,
        discountRate: line.discountRate,
        taxRate: line.taxRate,
      })
    }

    saveMutation.mutate({
      prId: po?.prId,
      supplierId,
      warehouseId,
      orderDate,
      expectedDate: expectedDate || undefined,
      notes: notes.trim() || undefined,
      lines: payloadLines,
      version: isNew ? undefined : po?.version,
    })
  }

  return (
    <div className="min-w-0 space-y-4">
      {/* Sticky Document Header Bar */}
      <div className="sticky top-0 z-20 -mx-4 -mt-4 border-b border-border bg-surface px-4 py-3 lg:-mx-5 lg:-mt-5 lg:px-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="min-w-0 space-y-1.5">
            <div className="flex flex-wrap items-center gap-2">
              <Link
                to="/purchasing/orders"
                className="inline-flex items-center gap-1 text-[12px] text-ink-secondary hover:text-ink"
              >
                <ArrowLeft className="h-3.5 w-3.5" strokeWidth={1.7} />
                {tr('Danh sách đơn mua', 'PO List')}
              </Link>
              <span className="text-border-strong">/</span>
              <h1 className="font-mono text-[16px] font-semibold text-ink">
                {isNew ? tr('ĐƠN ĐẶT MUA HÀNG MỚI', 'NEW PURCHASE ORDER') : (po?.poNo ?? id)}
              </h1>
              <StatusIndicator status={status} variant="header" />
            </div>
            <DocumentStepper
              steps={poSteps}
              currentStep={stepIndexFor(status)}
              isErrorState={status === 'REJECTED' || status === 'CANCELLED'}
            />
          </div>

          <div className="flex flex-wrap items-center gap-1.5">
            {isEditable && (
              <>
                <Button
                  variant="secondary"
                  loading={saveMutation.isPending}
                  onClick={handleSaveDraft}
                >
                  {tr('Lưu nháp', 'Save Draft')}
                </Button>
                {!isNew && (
                  <Button variant="primary" onClick={() => setDialog('submit')}>
                    {tr('Gửi phê duyệt', 'Submit for Approval')}
                  </Button>
                )}
              </>
            )}
            {status === 'PENDING_APPROVAL' && (
              <PermissionGate permission="purchasing:po:approve">
                <Button variant="dangerOutline" onClick={() => setDialog('reject')}>
                  {tr('Từ chối', 'Reject')}
                </Button>
                <Button variant="primary" onClick={() => setDialog('approve')}>
                  {tr('Phê duyệt', 'Approve')}
                </Button>
              </PermissionGate>
            )}
            {(status === 'DRAFT' || status === 'PENDING_APPROVAL' || status === 'APPROVED') && !isNew && (
              <Button variant="dangerOutline" onClick={() => setDialog('cancel')}>
                {tr('Hủy đơn mua', 'Cancel PO')}
              </Button>
            )}
          </div>
        </div>
      </div>

      {formError && (
        <div className="rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2 text-[12.5px] text-status-danger">
          {formError}
        </div>
      )}
      {saveSuccess && (
        <div className="rounded-[3px] border border-status-success/40 bg-[#f0fdf4] px-3 py-2 text-[12.5px] text-status-success">
          {saveSuccess}
        </div>
      )}

      {/* Metadata Grid */}
      <div className="grid grid-cols-1 gap-4 rounded-[4px] border border-border bg-surface p-4 md:grid-cols-2 xl:grid-cols-4">
        <div>
          <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
            {tr('Nhà cung cấp', 'Supplier')} <span className="text-status-danger">*</span>
          </label>
          <select
            disabled={!isEditable || suppliersQuery.isLoading}
            value={supplierId}
            onChange={(e) => setSupplierId(e.target.value)}
            className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none disabled:bg-canvas"
          >
            <option value="">
              {suppliersQuery.isLoading
                ? tr('Đang tải nhà cung cấp...', 'Loading suppliers...')
                : tr('Chọn nhà cung cấp...', 'Select supplier...')}
            </option>
            {suppliers.map((s) => (
              <option key={s.id} value={s.id}>
                {s.code} — {s.name}
              </option>
            ))}
          </select>
        </div>
        <div>
          <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
            {tr('Kho nhập hàng', 'Receiving Warehouse')} <span className="text-status-danger">*</span>
          </label>
          <select
            disabled={!isEditable || warehousesQuery.isLoading}
            value={warehouseId}
            onChange={(e) => setWarehouseId(e.target.value)}
            className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none disabled:bg-canvas"
          >
            <option value="">
              {warehousesQuery.isLoading
                ? tr('Đang tải kho...', 'Loading warehouses...')
                : tr('Chọn kho nhập hàng...', 'Select warehouse...')}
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
            {tr('Ngày đặt hàng', 'Order Date')} <span className="text-status-danger">*</span>
          </label>
          <input
            type="date"
            disabled={!isEditable}
            value={orderDate}
            onChange={(e) => setOrderDate(e.target.value)}
            className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums focus:border-brand focus:outline-none disabled:bg-canvas"
          />
        </div>
        <div>
          <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
            {tr('Ngày giao hàng dự kiến', 'Expected Delivery Date')}
          </label>
          <input
            type="date"
            disabled={!isEditable}
            value={expectedDate}
            onChange={(e) => setExpectedDate(e.target.value)}
            className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums focus:border-brand focus:outline-none disabled:bg-canvas"
          />
        </div>
        <div className="md:col-span-2 xl:col-span-4">
          <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
            {tr('Ghi chú', 'Notes')}
          </label>
          <input
            type="text"
            maxLength={255}
            disabled={!isEditable}
            value={notes}
            onChange={(e) => setNotes(e.target.value)}
            placeholder={tr('Hướng dẫn giao hàng hoặc số tham chiếu nhà cung cấp...', 'Delivery instructions or supplier reference...')}
            className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none disabled:bg-canvas"
          />
        </div>
      </div>

      {/* Line Items Table */}
      <div className="min-w-0 overflow-hidden rounded-[4px] border border-border bg-surface">
        <div className="flex items-center justify-between border-b border-border bg-canvas px-3 py-2">
          <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
            {tr(`Dòng hàng (${activeLines.length})`, `Order Lines (${activeLines.length})`)}
          </span>
          {isEditable && (
            <Button
              size="xs"
              variant="secondary"
              onClick={() => setLines((prev) => [...prev, emptyPoLine(defaultTaxRate)])}
            >
              <Plus className="h-3 w-3" strokeWidth={1.8} />
              {tr('Thêm dòng', 'Add Line')}
            </Button>
          )}
        </div>

        <div className="erp-scroll overflow-x-auto">
          <table className="w-full border-collapse text-left">
            <thead className="border-b border-border bg-canvas/50 text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              <tr>
                <th className="min-w-[260px] px-3 py-2">{tr('Sản phẩm / Mã hàng', 'Product / SKU')}</th>
                <th className="min-w-[90px] px-3 py-2 text-right">{tr('Số lượng', 'Qty')}</th>
                <th className="min-w-[130px] px-3 py-2 text-right">{tr('Đơn giá', 'Unit Price')}</th>
                <th className="min-w-[90px] px-3 py-2 text-right">{tr('Chiết khấu %', 'Disc %')}</th>
                <th className="min-w-[96px] px-3 py-2 text-right">{tr('Thuế GTGT %', 'VAT %')}</th>
                <th className="min-w-[140px] px-3 py-2 text-right">{tr('Thành tiền', 'Line Total')}</th>
                {isEditable && <th className="w-[44px] px-2 py-2" />}
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {activeLines.map((line, idx) => {
                const net =
                  Number(line.orderedQty) *
                  Number(line.unitPrice) *
                  (1 - Number(line.discountRate) / 100)
                const computedLineTotal = net * (1 + Number(line.taxRate) / 100)
                const rowTaxOptions = taxRates.includes(Number(line.taxRate))
                  ? taxRates
                  : [...taxRates, Number(line.taxRate)].sort((a, b) => a - b)

                return (
                  <tr key={line.id ?? idx} className="h-[42px]">
                    <td className="px-3 py-1.5">
                      {isEditable ? (
                        <select
                          disabled={productsQuery.isLoading}
                          value={line.productId}
                          onChange={(e) => {
                            const selected = products.find((p) => p.id === e.target.value)
                            updateLine(idx, {
                              productId: e.target.value,
                              sku: selected?.sku ?? '',
                              productName: selected?.name ?? '',
                              uomCode: selected?.uomCode ?? '',
                              unitPrice:
                                selected && line.unitPrice === 0 && selected.standardCost != null
                                  ? Number(selected.standardCost)
                                  : line.unitPrice,
                            })
                          }}
                          className="h-[30px] w-full rounded-[3px] border border-border bg-surface px-2 text-[12px] focus:border-brand focus:outline-none"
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
                                {p.sku} — {p.name}
                              </option>
                            )
                          })}
                        </select>
                      ) : (
                        <span className="font-mono text-[12px] text-ink">
                          {line.sku} {line.productName ? `— ${line.productName}` : ''}
                        </span>
                      )}
                    </td>
                    <td className="px-3 py-1.5">
                      <input
                        type="number"
                        min={0.0001}
                        step="any"
                        disabled={!isEditable}
                        value={line.orderedQty}
                        onChange={(e) => updateLine(idx, { orderedQty: Number(e.target.value) || 0 })}
                        className="h-[30px] w-full rounded-[3px] border border-border px-2 text-right tabular-nums text-[12px] disabled:border-transparent disabled:bg-transparent"
                      />
                    </td>
                    <td className="px-3 py-1.5">
                      <input
                        type="number"
                        min={0}
                        step="any"
                        disabled={!isEditable}
                        value={line.unitPrice}
                        onChange={(e) => updateLine(idx, { unitPrice: Number(e.target.value) || 0 })}
                        className="h-[30px] w-full rounded-[3px] border border-border px-2 text-right tabular-nums text-[12px] disabled:border-transparent disabled:bg-transparent"
                      />
                    </td>
                    <td className="px-3 py-1.5">
                      <input
                        type="number"
                        min={0}
                        max={100}
                        step="any"
                        disabled={!isEditable}
                        value={line.discountRate}
                        onChange={(e) => updateLine(idx, { discountRate: Number(e.target.value) || 0 })}
                        className="h-[30px] w-full rounded-[3px] border border-border px-2 text-right tabular-nums text-[12px] disabled:border-transparent disabled:bg-transparent"
                      />
                    </td>
                    <td className="px-3 py-1.5">
                      {isEditable ? (
                        <select
                          value={line.taxRate}
                          onChange={(e) => updateLine(idx, { taxRate: Number(e.target.value) })}
                          className="h-[30px] w-full rounded-[3px] border border-border bg-surface px-1.5 text-right tabular-nums text-[12px] focus:border-brand focus:outline-none"
                        >
                          {rowTaxOptions.map((rate) => (
                            <option key={rate} value={rate}>
                              {rate}%
                            </option>
                          ))}
                        </select>
                      ) : (
                        <span className="block text-right tabular-nums text-[12px]">{line.taxRate}%</span>
                      )}
                    </td>
                    <td className="px-3 py-1.5 text-right">
                      <CurrencyText value={isEditable ? computedLineTotal : (line.lineTotal ?? computedLineTotal)} />
                    </td>
                    {isEditable && (
                      <td className="px-2 py-1.5 text-center">
                        <button
                          type="button"
                          disabled={lines.length <= 1}
                          onClick={() => setLines((prev) => prev.filter((_, i) => i !== idx))}
                          className="rounded-[2px] p-1 text-ink-muted hover:bg-surface-muted hover:text-status-danger disabled:opacity-30"
                          aria-label={tr('Xóa dòng', 'Remove line')}
                        >
                          <Trash2 className="h-3.5 w-3.5" strokeWidth={1.6} />
                        </button>
                      </td>
                    )}
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>

        {/* Right-aligned Totals Panel */}
        <div className="border-t border-border bg-canvas/40 p-4">
          <div className="ml-auto w-full space-y-1.5 text-[12.5px] md:w-[320px]">
            <div className="flex justify-between">
              <span className="text-ink-secondary">{tr('Tạm tính', 'Subtotal')}</span>
              <CurrencyText value={isEditable ? totals.subtotal : (po?.subtotal ?? totals.subtotal)} />
            </div>
            <div className="flex justify-between">
              <span className="text-ink-secondary">{tr('Chiết khấu', 'Discount')}</span>
              <CurrencyText value={-(isEditable ? totals.discount : Number(po?.discountAmount ?? totals.discount))} />
            </div>
            <div className="flex justify-between">
              <span className="text-ink-secondary">{tr('Thuế GTGT', 'VAT')}</span>
              <CurrencyText value={isEditable ? totals.tax : (po?.taxAmount ?? totals.tax)} />
            </div>
            <div className="flex justify-between border-t border-border-strong pt-2 text-[14px] font-semibold">
              <span className="text-ink">{tr('Tổng cộng', 'Grand Total')}</span>
              <CurrencyText value={isEditable ? totals.total : (po?.totalAmount ?? totals.total)} />
            </div>
          </div>
        </div>
      </div>

      {/* Bottom Tabs */}
      <div className="rounded-[4px] border border-border bg-surface">
        <div className="flex flex-wrap items-center gap-1 border-b border-border px-2">
          {(['linked', 'journal', 'attachments', 'audit'] as DetailTab[]).map((t) => (
            <button
              key={t}
              type="button"
              onClick={() => setTab(t)}
              className={cn(
                '-mb-px border-b-2 px-3 py-2 text-[12px] font-medium',
                tab === t ? 'border-brand text-brand' : 'border-transparent text-ink-secondary hover:text-ink',
              )}
            >
              {t === 'linked'
                ? tr('Chứng từ liên quan (Phiếu nhập / Hóa đơn)', 'Linked Documents (GRN / Bills)')
                : t === 'journal'
                  ? tr('Bút toán kế toán', 'Journal Entries')
                  : t === 'attachments'
                    ? tr('Tài liệu đính kèm', 'Attachments')
                    : tr('Lịch sử thao tác', 'Audit History')}
            </button>
          ))}
        </div>
        <div className="p-4 text-[12.5px] text-ink-muted">
          {tab === 'linked' &&
            tr(
              'Các phiếu nhập kho và hóa đơn nhà cung cấp liên quan sẽ hiển thị tại đây sau khi được tạo từ đơn mua này.',
              'Linked GRNs and Supplier Bills appear here once created against this PO.',
            )}
          {tab === 'journal' &&
            tr(
              'Các bút toán kép cân bằng (Nợ hàng tồn kho 1200 / Có hàng về chưa hóa đơn 2020) sẽ hiển thị sau khi xác nhận phiếu nhập kho.',
              'Balanced double-entry lines (DR 1200 Inventory / CR 2020 GRNI) appear once GRNs are confirmed.',
            )}
          {tab === 'attachments' && (
            !isNew && id ? (
              <AttachmentsPanel entityType="PURCHASE_ORDER" entityId={id} />
            ) : (
              tr(
                'Hãy lưu nháp đơn đặt mua trước khi tải tệp đính kèm.',
                'Save the draft purchase order before uploading attachments.',
              )
            )
          )}
          {tab === 'audit' &&
            tr(
              'Lịch sử chuyển trạng thái, người duyệt và lý do từ chối/hủy sẽ hiển thị tại đây.',
              'State transitions, approver, and rejection/cancellation reasons appear here.',
            )}
        </div>
      </div>

      <ConfirmActionDialog
        open={dialog !== null}
        title={
          dialog === 'submit'
            ? tr('Gửi đơn mua để phê duyệt?', 'Submit PO for approval?')
            : dialog === 'approve'
              ? tr('Phê duyệt đơn đặt mua này?', 'Approve this Purchase Order?')
              : dialog === 'reject'
                ? tr('Từ chối đơn đặt mua này?', 'Reject this Purchase Order?')
                : tr('Hủy đơn đặt mua này?', 'Cancel this Purchase Order?')
        }
        impactSummary={
          dialog === 'submit'
            ? tr(
                'Đơn mua sẽ bị khóa chỉnh sửa trong khi chờ phê duyệt.',
                'This PO will be locked for editing while awaiting Director approval.',
              )
            : dialog === 'approve'
              ? tr(
                  'Cho phép bộ phận kho lập phiếu nhập hàng theo đơn đặt mua này.',
                  'Authorizes Warehouse to receive goods (GRN) against this PO.',
                )
              : dialog === 'reject'
                ? tr(
                    'Đơn mua chuyển về trạng thái Từ chối kèm lý do đã ghi nhận.',
                    'PO returns to Rejected state with your reason logged.',
                  )
                : tr(
                    'Không thể hủy đơn mua nếu đã có phiếu nhập kho được xác nhận.',
                    'Cancelling is blocked once any GRN has been confirmed.',
                  )
        }
        confirmLabel={
          dialog === 'submit'
            ? tr('Gửi duyệt', 'Submit')
            : dialog === 'approve'
              ? tr('Phê duyệt', 'Approve')
              : dialog === 'reject'
                ? tr('Từ chối', 'Reject')
                : tr('Hủy đơn mua', 'Cancel PO')
        }
        tone={dialog === 'reject' || dialog === 'cancel' ? 'danger' : 'primary'}
        reasonRequired={dialog === 'reject' || dialog === 'cancel'}
        reasonOptional={dialog === 'approve'}
        loading={actionMutation.isPending}
        onCancel={() => setDialog(null)}
        onConfirm={({ reason }) => actionMutation.mutate({ mode: dialog, reason })}
      />
    </div>
  )
}
