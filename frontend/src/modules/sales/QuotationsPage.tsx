import { useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Plus, Trash2 } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi } from '@/api/masterdataApi'
import { salesApi, type QuotationDto, type SaveQuotationRequest } from '@/api/salesApi'
import {
  CurrencyText,
  DataTable,
  PermissionGate,
  SlideOverDrawer,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

interface QuotationLineDraft {
  key: string
  productId: string
  qty: string
  unitPrice: string
  discountRate: string
  taxRate: string
}

function makeLineKey(): string {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function createEmptyQuotationLine(): QuotationLineDraft {
  return {
    key: makeLineKey(),
    productId: '',
    qty: '1',
    unitPrice: '0',
    discountRate: '0',
    taxRate: '10',
  }
}

export function QuotationsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [customerId, setCustomerId] = useState('')
  const [quoteDate, setQuoteDate] = useState(() => dayjs().format('YYYY-MM-DD'))
  const [validUntil, setValidUntil] = useState(() => dayjs().add(30, 'day').format('YYYY-MM-DD'))
  const [notes, setNotes] = useState('')
  const [lines, setLines] = useState<QuotationLineDraft[]>(() => [createEmptyQuotationLine()])
  const [formError, setFormError] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['sales', 'quotations', { page, size }],
    queryFn: () => salesApi.listQuotations({ page, size }),
    retry: false,
  })

  const customersQuery = useQuery({
    queryKey: ['masterdata', 'customers', 'lookup-active'],
    queryFn: () => masterdataApi.listCustomers({ page: 0, size: 100, isActive: true }),
    enabled: drawerOpen,
    staleTime: 60_000,
  })

  const productsQuery = useQuery({
    queryKey: ['masterdata', 'products', 'lookup-active'],
    queryFn: () => masterdataApi.listProducts({ page: 0, size: 100, isActive: true }),
    enabled: drawerOpen,
    staleTime: 60_000,
  })

  const products = productsQuery.data?.items ?? []
  const customers = customersQuery.data?.items ?? []

  const createMutation = useMutation({
    mutationFn: (payload: SaveQuotationRequest) => salesApi.createQuotation(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['sales', 'quotations'] })
      setDrawerOpen(false)
      setFormError(null)
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const handleOpenCreate = () => {
    setCustomerId('')
    setQuoteDate(dayjs().format('YYYY-MM-DD'))
    setValidUntil(dayjs().add(30, 'day').format('YYYY-MM-DD'))
    setNotes('')
    setLines([createEmptyQuotationLine()])
    setFormError(null)
    setDrawerOpen(true)
  }

  const updateLine = (key: string, patch: Partial<QuotationLineDraft>) => {
    setLines((prev) => prev.map((line) => (line.key === key ? { ...line, ...patch } : line)))
  }

  const handleProductChange = (key: string, productId: string) => {
    const product = products.find((p) => p.id === productId)
    updateLine(key, {
      productId,
      unitPrice: product ? String(product.salePrice) : '0',
    })
  }

  const totals = useMemo(() => {
    let subtotal = 0
    let discountAmount = 0
    let taxAmount = 0
    for (const line of lines) {
      const qty = Number(line.qty) || 0
      const price = Number(line.unitPrice) || 0
      const discRate = Number(line.discountRate) || 0
      const taxRate = Number(line.taxRate) || 0
      const gross = qty * price
      const disc = gross * (discRate / 100)
      const net = gross - disc
      const tax = net * (taxRate / 100)
      subtotal += gross
      discountAmount += disc
      taxAmount += tax
    }
    return {
      subtotal,
      discountAmount,
      taxAmount,
      total: subtotal - discountAmount + taxAmount,
    }
  }, [lines])

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    if (!customerId) {
      setFormError(tr('Vui lòng chọn khách hàng.', 'Please select a customer.'))
      return
    }
    if (!quoteDate) {
      setFormError(tr('Vui lòng chọn ngày báo giá.', 'Please select a quote date.'))
      return
    }
    if (lines.length === 0) {
      setFormError(tr('Cần ít nhất một dòng sản phẩm.', 'At least one quotation line is required.'))
      return
    }

    const parsedLines: SaveQuotationRequest['lines'] = []
    for (let i = 0; i < lines.length; i += 1) {
      const line = lines[i]
      const qty = Number(line.qty)
      const unitPrice = Number(line.unitPrice)
      const discountRate = line.discountRate === '' ? 0 : Number(line.discountRate)
      const taxRate = line.taxRate === '' ? 0 : Number(line.taxRate)
      if (!line.productId) {
        setFormError(tr(`Dòng ${i + 1}: chưa chọn sản phẩm.`, `Line ${i + 1}: please select a product.`))
        return
      }
      if (!Number.isFinite(qty) || qty <= 0) {
        setFormError(tr(`Dòng ${i + 1}: số lượng phải lớn hơn 0.`, `Line ${i + 1}: quantity must be greater than zero.`))
        return
      }
      if (!Number.isFinite(unitPrice) || unitPrice < 0) {
        setFormError(tr(`Dòng ${i + 1}: đơn giá phải >= 0.`, `Line ${i + 1}: unit price must be >= 0.`))
        return
      }
      if (!Number.isFinite(discountRate) || discountRate < 0 || discountRate > 100) {
        setFormError(tr(`Dòng ${i + 1}: chiết khấu phải từ 0 đến 100%.`, `Line ${i + 1}: discount must be between 0 and 100%.`))
        return
      }
      if (!Number.isFinite(taxRate) || taxRate < 0 || taxRate > 100) {
        setFormError(tr(`Dòng ${i + 1}: thuế suất phải từ 0 đến 100%.`, `Line ${i + 1}: tax rate must be between 0 and 100%.`))
        return
      }
      parsedLines.push({
        productId: line.productId,
        qty,
        unitPrice,
        discountRate,
        taxRate,
      })
    }

    setFormError(null)
    createMutation.mutate({
      customerId,
      quoteDate,
      validUntil: validUntil || undefined,
      notes: notes.trim() || undefined,
      lines: parsedLines,
    })
  }

  const columns = useMemo<ColumnDef<QuotationDto>[]>(
    () => [
      { accessorKey: 'qtNo', header: tr('Số báo giá', 'Quotation No.'), cell: ({ row }) => <span className="text-[12.5px] font-medium text-brand">{row.original.qtNo}</span>, meta: { minWidth: 130 } },
      { accessorKey: 'customerName', header: tr('Khách hàng', 'Customer'), cell: ({ row }) => <span className="block max-w-[240px] truncate text-ink">{row.original.customerName}</span>, meta: { minWidth: 200 } },
      { accessorKey: 'validUntil', header: tr('Hiệu lực đến', 'Valid Until'), cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.validUntil}</span>, meta: { minWidth: 115 } },
      { accessorKey: 'totalAmount', header: tr('Tổng tiền (VND)', 'Total (VND)'), cell: ({ row }) => <CurrencyText value={row.original.totalAmount} />, meta: { minWidth: 140, align: 'right' } },
      { accessorKey: 'status', header: tr('Trạng thái', 'Status'), cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 140 } },
    ],
    [tr],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Báo giá khách hàng', 'Quotations')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr('Báo giá gửi cho khách hàng doanh nghiệp trước khi chuyển thành đơn đặt bán hàng.', 'Price offers sent to business customers prior to Sales Order conversion.')}
          </p>
        </div>
        <PermissionGate permission="sales:quotation:write">
          <Button variant="primary" onClick={handleOpenCreate}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo báo giá mới', 'New Quotation')}
          </Button>
        </PermissionGate>
      </div>

      <DataTable
        data={query.data?.items ?? []}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle={tr('Chưa có báo giá nào.', 'No quotations found.')}
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: setPage, onPageSizeChange: (s) => { setSize(s); setPage(0) } }}
      />

      <SlideOverDrawer
        open={drawerOpen}
        size="lg"
        title={tr('Tạo báo giá khách hàng', 'New Customer Quotation')}
        subtitle={tr(
          'Khởi tạo báo giá ở trạng thái Nháp với danh sách sản phẩm và thuế suất.',
          'Create a DRAFT quotation with line items, discounts, and VAT rates.',
        )}
        onClose={() => {
          if (!createMutation.isPending) setDrawerOpen(false)
        }}
        footer={
          <>
            <Button variant="secondary" disabled={createMutation.isPending} onClick={() => setDrawerOpen(false)}>
              {tr('Hủy', 'Cancel')}
            </Button>
            <Button variant="primary" type="submit" form="quotation-create-form" loading={createMutation.isPending}>
              {tr('Lưu báo giá', 'Save Quotation')}
            </Button>
          </>
        }
      >
        <form id="quotation-create-form" onSubmit={handleSubmit} className="space-y-4">
          {formError && (
            <div className="rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
              {formError}
            </div>
          )}

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1 sm:col-span-2">
              <label htmlFor="qt-customer" className="block text-[12px] font-medium text-ink">
                {tr('Khách hàng', 'Customer')} <span className="text-status-danger">*</span>
              </label>
              <select
                id="qt-customer"
                required
                value={customerId}
                onChange={(e) => setCustomerId(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
              >
                <option value="">
                  {customersQuery.isLoading
                    ? tr('Đang tải khách hàng...', 'Loading customers...')
                    : tr('-- Chọn khách hàng --', '-- Select customer --')}
                </option>
                {customers.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.code} — {c.name}
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1">
              <label htmlFor="qt-date" className="block text-[12px] font-medium text-ink">
                {tr('Ngày báo giá', 'Quote Date')} <span className="text-status-danger">*</span>
              </label>
              <input
                id="qt-date"
                type="date"
                required
                value={quoteDate}
                onChange={(e) => setQuoteDate(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums text-ink focus:border-brand focus:outline-none"
              />
            </div>

            <div className="space-y-1">
              <label htmlFor="qt-valid-until" className="block text-[12px] font-medium text-ink">
                {tr('Hiệu lực đến', 'Valid Until')}
              </label>
              <input
                id="qt-valid-until"
                type="date"
                value={validUntil}
                onChange={(e) => setValidUntil(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums text-ink focus:border-brand focus:outline-none"
              />
            </div>

            <div className="space-y-1 sm:col-span-2">
              <label htmlFor="qt-notes" className="block text-[12px] font-medium text-ink">
                {tr('Ghi chú', 'Notes')}
              </label>
              <input
                id="qt-notes"
                type="text"
                maxLength={255}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder={tr('Điều khoản giao hàng hoặc ghi chú nội bộ...', 'Delivery terms or internal notes...')}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
              />
            </div>
          </div>

          <div className="space-y-2 border-t border-border pt-3">
            <div className="flex items-center justify-between">
              <span className="text-[12px] font-semibold text-ink">
                {tr('Chi tiết sản phẩm', 'Line Items')} <span className="text-status-danger">*</span>
              </span>
              <Button
                size="xs"
                variant="secondary"
                onClick={() => setLines((prev) => [...prev, createEmptyQuotationLine()])}
              >
                <Plus className="h-3 w-3" strokeWidth={1.8} />
                {tr('Thêm dòng', 'Add Line')}
              </Button>
            </div>

            <div className="space-y-2">
              {lines.map((line, idx) => (
                <div key={line.key} className="space-y-2 rounded-[3px] border border-border bg-canvas/50 p-2.5">
                  <div className="flex items-center gap-2">
                    <span className="w-5 shrink-0 text-[11px] font-mono text-ink-muted">#{idx + 1}</span>
                    <select
                      aria-label={tr(`Sản phẩm dòng ${idx + 1}`, `Line ${idx + 1} product`)}
                      value={line.productId}
                      onChange={(e) => handleProductChange(line.key, e.target.value)}
                      className="h-[32px] min-w-0 flex-1 rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] text-ink focus:border-brand focus:outline-none"
                    >
                      <option value="">{tr('-- Chọn sản phẩm --', '-- Select product --')}</option>
                      {products.map((p) => (
                        <option key={p.id} value={p.id}>
                          {p.sku} — {p.name}
                        </option>
                      ))}
                    </select>
                    <button
                      type="button"
                      disabled={lines.length <= 1}
                      onClick={() => setLines((prev) => prev.filter((item) => item.key !== line.key))}
                      aria-label={tr(`Xóa dòng ${idx + 1}`, `Remove line ${idx + 1}`)}
                      className="rounded-[2px] p-1 text-ink-muted hover:bg-surface-muted hover:text-status-danger disabled:opacity-30"
                    >
                      <Trash2 className="h-3.5 w-3.5" strokeWidth={1.7} />
                    </button>
                  </div>

                  <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
                    <label className="space-y-0.5">
                      <span className="block text-[10.5px] text-ink-muted">{tr('Số lượng', 'Qty')}</span>
                      <input
                        type="number"
                        min="0.0001"
                        step="any"
                        value={line.qty}
                        onChange={(e) => updateLine(line.key, { qty: e.target.value })}
                        className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                      />
                    </label>
                    <label className="space-y-0.5">
                      <span className="block text-[10.5px] text-ink-muted">{tr('Đơn giá (VND)', 'Unit Price')}</span>
                      <input
                        type="number"
                        min="0"
                        step="any"
                        value={line.unitPrice}
                        onChange={(e) => updateLine(line.key, { unitPrice: e.target.value })}
                        className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                      />
                    </label>
                    <label className="space-y-0.5">
                      <span className="block text-[10.5px] text-ink-muted">{tr('Chiết khấu (%)', 'Discount (%)')}</span>
                      <input
                        type="number"
                        min="0"
                        max="100"
                        step="any"
                        value={line.discountRate}
                        onChange={(e) => updateLine(line.key, { discountRate: e.target.value })}
                        className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                      />
                    </label>
                    <label className="space-y-0.5">
                      <span className="block text-[10.5px] text-ink-muted">{tr('Thuế GTGT (%)', 'VAT (%)')}</span>
                      <input
                        type="number"
                        min="0"
                        max="100"
                        step="any"
                        value={line.taxRate}
                        onChange={(e) => updateLine(line.key, { taxRate: e.target.value })}
                        className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                      />
                    </label>
                  </div>
                </div>
              ))}
            </div>

            <div className="space-y-1 rounded-[3px] border border-border bg-surface px-3 py-2.5 text-[12px]">
              <div className="flex justify-between text-ink-secondary">
                <span>{tr('Tạm tính', 'Subtotal')}</span>
                <CurrencyText value={totals.subtotal} />
              </div>
              <div className="flex justify-between text-ink-secondary">
                <span>{tr('Chiết khấu', 'Discount')}</span>
                <CurrencyText value={totals.discountAmount} />
              </div>
              <div className="flex justify-between text-ink-secondary">
                <span>{tr('Thuế GTGT', 'VAT')}</span>
                <CurrencyText value={totals.taxAmount} />
              </div>
              <div className="flex justify-between border-t border-border pt-1.5 text-[13px] font-semibold text-ink">
                <span>{tr('Tổng cộng (VND)', 'Total (VND)')}</span>
                <CurrencyText value={totals.total} />
              </div>
            </div>
          </div>
        </form>
      </SlideOverDrawer>
    </div>
  )
}
