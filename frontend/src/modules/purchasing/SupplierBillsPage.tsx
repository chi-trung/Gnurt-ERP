import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { useNavigate } from 'react-router-dom'
import { GitBranch, Plus, RotateCcw, Scale, Search, Trash2 } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi } from '@/api/masterdataApi'
import {
  purchasingApi,
  type SaveBillRequest,
  type SupplierBillDto,
} from '@/api/purchasingApi'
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
import { toast } from '@/stores/toastStore'

interface BillFormLine {
  productId: string
  description: string
  qty: string
  unitPrice: string
  taxRate: string
}

function emptyBillLine(defaultTaxRate: number): BillFormLine {
  return {
    productId: '',
    description: '',
    qty: '1',
    unitPrice: '0',
    taxRate: String(defaultTaxRate),
  }
}

export function SupplierBillsPage() {
  const tr = useTr()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [targetBill, setTargetBill] = useState<SupplierBillDto | null>(null)
  const [matchBill, setMatchBill] = useState<SupplierBillDto | null>(null)

  const [drawerOpen, setDrawerOpen] = useState(false)
  const [supplierId, setSupplierId] = useState('')
  const [supplierInvoiceRef, setSupplierInvoiceRef] = useState('')
  const [poId, setPoId] = useState('')
  const [billDate, setBillDate] = useState(() => dayjs().format('YYYY-MM-DD'))
  const [dueDate, setDueDate] = useState(() => dayjs().add(30, 'day').format('YYYY-MM-DD'))
  const [lines, setLines] = useState<BillFormLine[]>([emptyBillLine(10)])
  const [formError, setFormError] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['purchasing', 'bills', { page, size, search }],
    queryFn: () => purchasingApi.listBills({ page, size, search: search.trim() || undefined }),
    retry: false,
  })

  const suppliersQuery = useQuery({
    queryKey: ['masterdata', 'suppliers', 'active-options'],
    queryFn: () => masterdataApi.listSuppliers({ page: 0, size: 200, isActive: true }),
    enabled: drawerOpen,
    retry: false,
  })

  const ordersQuery = useQuery({
    queryKey: ['purchasing', 'orders', 'bill-ref-options'],
    queryFn: () => purchasingApi.listOrders({ page: 0, size: 100 }),
    enabled: drawerOpen,
    retry: false,
  })

  const productsQuery = useQuery({
    queryKey: ['masterdata', 'products', 'active-options'],
    queryFn: () => masterdataApi.listProducts({ page: 0, size: 200, isActive: true }),
    enabled: drawerOpen,
    retry: false,
  })

  const taxesQuery = useQuery({
    queryKey: ['masterdata', 'taxes'],
    queryFn: () => masterdataApi.listTaxes(),
    enabled: drawerOpen,
    retry: false,
  })

  const suppliers = suppliersQuery.data?.items ?? []
  const orders = ordersQuery.data?.items ?? []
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

  const resetForm = () => {
    setSupplierId('')
    setSupplierInvoiceRef('')
    setPoId('')
    setBillDate(dayjs().format('YYYY-MM-DD'))
    setDueDate(dayjs().add(30, 'day').format('YYYY-MM-DD'))
    setLines([emptyBillLine(defaultTaxRate)])
    setFormError(null)
  }

  const createMutation = useMutation({
    mutationFn: (payload: SaveBillRequest) => purchasingApi.createBill(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'bills'] })
      setDrawerOpen(false)
      resetForm()
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const matchQuery = useQuery({
    queryKey: ['purchasing', 'bills', 'three-way-match', matchBill?.id],
    queryFn: () => purchasingApi.getThreeWayMatch(matchBill!.id),
    enabled: Boolean(matchBill),
    retry: false,
  })

  const postMutation = useMutation({
    mutationFn: (id: string) => purchasingApi.postBill(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'bills'] })
      toast.success(tr('Đã ghi sổ hóa đơn nhà cung cấp', 'Supplier bill posted'), targetBill?.billNo)
      setTargetBill(null)
    },
    onError: (err) => {
      toast.error(tr('Ghi sổ thất bại', 'Post failed'), extractApiErrorMessage(err).message)
    },
  })

  const totals = useMemo(() => {
    let subtotal = 0
    let tax = 0
    for (const line of lines) {
      const qty = Number(line.qty) || 0
      const price = Number(line.unitPrice) || 0
      const rate = Number(line.taxRate) || 0
      const net = qty * price
      subtotal += net
      tax += net * (rate / 100)
    }
    return { subtotal, tax, total: subtotal + tax }
  }, [lines])

  const handleOpenCreate = () => {
    resetForm()
    setDrawerOpen(true)
  }

  const handleSelectPo = async (nextPoId: string) => {
    setPoId(nextPoId)
    if (!nextPoId) return
    const summary = orders.find((o) => o.id === nextPoId)
    if (summary) setSupplierId(summary.supplierId)
    try {
      const detail = await purchasingApi.getOrder(nextPoId)
      setSupplierId(detail.supplierId)
      if (detail.lines && detail.lines.length > 0) {
        setLines(
          detail.lines.map((l) => ({
            productId: l.productId,
            description: l.productName ?? l.sku ?? '',
            qty: String(Number(l.orderedQty)),
            unitPrice: String(Number(l.unitPrice)),
            taxRate: String(Number(l.taxRate)),
          })),
        )
      }
    } catch {
      // keep manual lines if detail fetch fails
    }
  }

  const handleUpdateLine = (idx: number, patch: Partial<BillFormLine>) => {
    setLines((prev) => prev.map((row, i) => (i === idx ? { ...row, ...patch } : row)))
  }

  const handleSubmit = () => {
    setFormError(null)
    if (!supplierId) {
      setFormError(tr('Vui lòng chọn nhà cung cấp.', 'Please select a supplier.'))
      return
    }
    if (!billDate || !dueDate) {
      setFormError(
        tr('Vui lòng chọn ngày hóa đơn và hạn thanh toán.', 'Please select bill date and due date.'),
      )
      return
    }
    if (dueDate < billDate) {
      setFormError(
        tr(
          'Hạn thanh toán phải lớn hơn hoặc bằng ngày hóa đơn.',
          'Due date must be on or after the bill date.',
        ),
      )
      return
    }
    if (lines.length === 0) {
      setFormError(tr('Cần ít nhất một dòng hóa đơn.', 'At least one bill line is required.'))
      return
    }
    const payloadLines: SaveBillRequest['lines'] = []
    for (const line of lines) {
      const description = line.description.trim()
      if (!description) {
        setFormError(
          tr('Mô tả dòng hóa đơn không được để trống.', 'Every bill line requires a description.'),
        )
        return
      }
      const qty = Number(line.qty)
      const unitPrice = Number(line.unitPrice)
      const taxRate = Number(line.taxRate || '0')
      if (!Number.isFinite(qty) || qty <= 0) {
        setFormError(tr('Số lượng phải lớn hơn 0.', 'Quantity must be greater than zero.'))
        return
      }
      if (!Number.isFinite(unitPrice) || unitPrice < 0) {
        setFormError(tr('Đơn giá phải >= 0.', 'Unit price must be >= 0.'))
        return
      }
      if (!Number.isFinite(taxRate) || taxRate < 0 || taxRate > 100) {
        setFormError(tr('Thuế GTGT phải từ 0% đến 100%.', 'Tax rate must be between 0% and 100%.'))
        return
      }
      payloadLines.push({
        productId: line.productId || undefined,
        description,
        qty,
        unitPrice,
        taxRate,
      })
    }

    createMutation.mutate({
      supplierInvoiceRef: supplierInvoiceRef.trim() || undefined,
      supplierId,
      poId: poId || undefined,
      billDate,
      dueDate,
      lines: payloadLines,
    })
  }

  const columns = useMemo<ColumnDef<SupplierBillDto>[]>(
    () => [
      {
        accessorKey: 'billNo',
        header: 'Bill No.',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.billNo}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'supplierName',
        header: 'Supplier',
        cell: ({ row }) => (
          <span className="block max-w-[240px] truncate font-medium text-ink">
            {row.original.supplierName}
          </span>
        ),
        meta: { minWidth: 200 },
      },
      {
        accessorKey: 'poNo',
        header: 'PO Ref',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.poNo ?? '—'}
          </span>
        ),
        meta: { minWidth: 120 },
      },
      {
        accessorKey: 'dueDate',
        header: 'Due Date',
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.dueDate}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'totalAmount',
        header: 'Total (VND)',
        cell: ({ row }) => <CurrencyText value={row.original.totalAmount} />,
        meta: { minWidth: 130, align: 'right' },
      },
      {
        accessorKey: 'paidAmount',
        header: 'Paid (VND)',
        cell: ({ row }) => <CurrencyText value={row.original.paidAmount} />,
        meta: { minWidth: 130, align: 'right' },
      },
      {
        accessorKey: 'status',
        header: 'Status',
        cell: ({ row }) => <StatusIndicator status={row.original.status} />,
        meta: { minWidth: 135 },
      },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 230, align: 'right' },
        cell: ({ row }) => (
          <div className="flex items-center justify-end gap-1">
            <Button
              size="xs"
              variant="ghost"
              onClick={() =>
                navigate(`/reporting/traceability?entityType=BILL&entityId=${row.original.id}`)
              }
              title={tr('Truy vết chứng từ', 'Trace document lineage')}
            >
              <GitBranch className="h-3.5 w-3.5" strokeWidth={1.7} />
              {tr('Truy vết', 'Trace')}
            </Button>
            {row.original.poNo && (
              <Button
                size="xs"
                variant="ghost"
                onClick={() => setMatchBill(row.original)}
                title={tr('Kiểm tra đối chiếu 3 bên', 'Inspect 3-way match')}
              >
                <Scale className="h-3.5 w-3.5" strokeWidth={1.7} />
                {tr('3 bên', 'Match')}
              </Button>
            )}
            {row.original.status === 'DRAFT' ? (
              <PermissionGate permission="purchasing:bill:post">
                <Button size="xs" variant="primary" onClick={() => setTargetBill(row.original)}>
                  {tr('Ghi sổ', 'Post')}
                </Button>
              </PermissionGate>
            ) : null}
          </div>
        ),
      },
    ],
    [tr, navigate],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Hóa đơn nhà cung cấp', 'Supplier Bills')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Khi ghi sổ sẽ ghi nhận thuế giá trị gia tăng đầu vào và công nợ phải trả nhà cung cấp.',
              'Posting clears GRNI, records Input VAT, and books Accounts Payable.',
            )}
          </p>
        </div>

        <PermissionGate permission="purchasing:bill:write">
          <Button variant="primary" onClick={handleOpenCreate}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo hóa đơn mới', 'New Bill')}
          </Button>
        </PermissionGate>
      </div>

      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <div className="relative min-w-[200px] flex-1 sm:max-w-[300px]">
          <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted" strokeWidth={1.7} />
          <input
            type="text"
            value={search}
            onChange={(e) => { setSearch(e.target.value); setPage(0) }}
            placeholder={tr('Tìm số hóa đơn hoặc nhà cung cấp...', 'Search bill number or supplier...')}
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
          />
        </div>
        {search && (
          <Button size="sm" variant="ghost" onClick={() => { setSearch(''); setPage(0) }}>
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            {tr('Đặt lại', 'Reset')}
          </Button>
        )}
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
        emptyTitle={tr('Chưa có hóa đơn nhà cung cấp nào.', 'No supplier bills found.')}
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
        title={tr('Tạo hóa đơn nhà cung cấp', 'New Supplier Bill')}
        subtitle={tr(
          'Lập hóa đơn nháp (DRAFT) trước khi ghi sổ công nợ phải trả.',
          'Create a DRAFT supplier bill prior to posting Accounts Payable.',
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
                {tr('Đơn đặt mua tham chiếu', 'Reference PO')}
              </label>
              <select
                value={poId}
                onChange={(e) => { void handleSelectPo(e.target.value) }}
                disabled={ordersQuery.isLoading}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none disabled:bg-canvas"
              >
                <option value="">{tr('Không liên kết PO', 'No linked PO')}</option>
                {orders.map((o) => (
                  <option key={o.id} value={o.id}>
                    {o.poNo} — {o.supplierName}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Số hóa đơn NCC', 'Supplier Invoice Ref')}
              </label>
              <input
                type="text"
                maxLength={64}
                value={supplierInvoiceRef}
                onChange={(e) => setSupplierInvoiceRef(e.target.value)}
                placeholder="INV-2026-001"
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 font-mono text-[12.5px] focus:border-brand focus:outline-none"
              />
            </div>

            <div className="sm:col-span-2">
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Nhà cung cấp', 'Supplier')} <span className="text-status-danger">*</span>
              </label>
              <select
                value={supplierId}
                onChange={(e) => setSupplierId(e.target.value)}
                disabled={suppliersQuery.isLoading}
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
                {tr('Ngày hóa đơn', 'Bill Date')} <span className="text-status-danger">*</span>
              </label>
              <input
                type="date"
                value={billDate}
                onChange={(e) => setBillDate(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums focus:border-brand focus:outline-none"
              />
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Hạn thanh toán', 'Due Date')} <span className="text-status-danger">*</span>
              </label>
              <input
                type="date"
                value={dueDate}
                onChange={(e) => setDueDate(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums focus:border-brand focus:outline-none"
              />
            </div>
          </div>

          <div className="space-y-2 border-t border-border pt-3">
            <div className="flex items-center justify-between">
              <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
                {tr(`Dòng hóa đơn (${lines.length})`, `Bill Lines (${lines.length})`)}
              </span>
              <Button
                size="xs"
                variant="secondary"
                onClick={() => setLines((prev) => [...prev, emptyBillLine(defaultTaxRate)])}
              >
                <Plus className="h-3 w-3" strokeWidth={1.8} />
                {tr('Thêm dòng', 'Add Line')}
              </Button>
            </div>

            <div className="space-y-2.5">
              {lines.map((line, idx) => {
                const numericRate = Number(line.taxRate)
                const rowTaxOptions = taxRates.includes(numericRate)
                  ? taxRates
                  : [...taxRates, numericRate].sort((a, b) => a - b)

                return (
                  <div
                    key={idx}
                    className="grid grid-cols-1 gap-2 rounded-[4px] border border-border bg-canvas/40 p-2.5 sm:grid-cols-12"
                  >
                    <div className="flex items-center gap-2 sm:col-span-5">
                      <select
                        value={line.productId}
                        onChange={(e) => {
                          const selected = products.find((p) => p.id === e.target.value)
                          handleUpdateLine(idx, {
                            productId: e.target.value,
                            description:
                              selected && !line.description.trim()
                                ? `${selected.sku} — ${selected.name}`
                                : line.description,
                            unitPrice:
                              selected && Number(line.unitPrice) === 0 && selected.standardCost != null
                                ? String(Number(selected.standardCost))
                                : line.unitPrice,
                          })
                        }}
                        className="h-[30px] min-w-0 flex-1 rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] focus:border-brand focus:outline-none"
                      >
                        <option value="">{tr('Sản phẩm (tùy chọn)', 'Product (optional)')}</option>
                        {products.map((p) => (
                          <option key={p.id} value={p.id}>
                            {p.sku} — {p.name}
                          </option>
                        ))}
                      </select>
                    </div>
                    <div className="flex items-center gap-1.5 sm:col-span-7">
                      <input
                        type="text"
                        maxLength={255}
                        value={line.description}
                        onChange={(e) => handleUpdateLine(idx, { description: e.target.value })}
                        placeholder={tr('Mô tả chi phí / hàng hóa *', 'Line description *')}
                        className="h-[30px] min-w-0 flex-1 rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] focus:border-brand focus:outline-none"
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
                    <div className="sm:col-span-5">
                      <label className="mb-0.5 block text-[10.5px] text-ink-muted">
                        {tr('Đơn giá (VND)', 'Unit Price (VND)')} *
                      </label>
                      <input
                        type="number"
                        min={0}
                        step="any"
                        value={line.unitPrice}
                        onChange={(e) => handleUpdateLine(idx, { unitPrice: e.target.value })}
                        className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                      />
                    </div>
                    <div className="sm:col-span-4">
                      <label className="mb-0.5 block text-[10.5px] text-ink-muted">
                        {tr('Thuế GTGT %', 'VAT %')}
                      </label>
                      <select
                        value={line.taxRate}
                        onChange={(e) => handleUpdateLine(idx, { taxRate: e.target.value })}
                        className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                      >
                        {rowTaxOptions.map((rate) => (
                          <option key={rate} value={String(rate)}>
                            {rate}%
                          </option>
                        ))}
                      </select>
                    </div>
                  </div>
                )
              })}
            </div>

            <div className="space-y-1 border-t border-border pt-2.5 text-[12.5px]">
              <div className="flex justify-between">
                <span className="text-ink-secondary">{tr('Tạm tính', 'Subtotal')}</span>
                <CurrencyText value={totals.subtotal} />
              </div>
              <div className="flex justify-between">
                <span className="text-ink-secondary">{tr('Thuế GTGT', 'VAT')}</span>
                <CurrencyText value={totals.tax} />
              </div>
              <div className="flex justify-between border-t border-border-strong pt-1.5 text-[13.5px] font-semibold">
                <span className="text-ink">{tr('Tổng cộng', 'Grand Total')}</span>
                <CurrencyText value={totals.total} />
              </div>
            </div>
          </div>
        </div>
      </SlideOverDrawer>

      {/* 3-Way Match Inspection Drawer (#101) */}
      <SlideOverDrawer
        open={Boolean(matchBill)}
        title={tr(`Đối chiếu 3 bên — ${matchBill?.billNo ?? ''}`, `3-Way Match — ${matchBill?.billNo ?? ''}`)}
        subtitle={
          matchQuery.data
            ? tr(
                `Đơn mua: ${matchQuery.data.poNo ?? '—'} · Sai số giá cho phép: ±${Number(matchQuery.data.tolerancePct)}%`,
                `PO: ${matchQuery.data.poNo ?? '—'} · Price tolerance: ±${Number(matchQuery.data.tolerancePct)}%`,
              )
            : tr('So sánh số lượng và đơn giá giữa Đơn mua, Phiếu nhập và Hóa đơn NCC', 'Comparing PO vs GRN vs Supplier Bill')
        }
        size="lg"
        onClose={() => setMatchBill(null)}
      >
        {matchQuery.isLoading ? (
          <div className="h-36 animate-pulse rounded-[4px] bg-surface-muted" />
        ) : matchQuery.data ? (
          <div className="space-y-3">
            <div className="flex items-center justify-between rounded-[4px] border border-border bg-surface-muted px-3.5 py-2 text-[12.5px]">
              <span className="font-medium text-ink-secondary">{tr('Kết quả tổng thể', 'Overall status')}</span>
              <StatusIndicator status={matchQuery.data.overallStatus} variant="header" />
            </div>
            <div className="erp-scroll overflow-x-auto rounded-[4px] border border-border">
              <table className="w-full border-collapse text-left text-[12px]">
                <thead className="border-b border-border bg-canvas text-[10.5px] font-semibold uppercase text-ink-secondary">
                  <tr>
                    <th className="px-3 py-2">{tr('Sản phẩm', 'Product')}</th>
                    <th className="px-3 py-2 text-right">{tr('SL PO', 'PO Qty')}</th>
                    <th className="px-3 py-2 text-right">{tr('SL nhập', 'GRN Qty')}</th>
                    <th className="px-3 py-2 text-right">{tr('SL hóa đơn', 'Bill Qty')}</th>
                    <th className="px-3 py-2 text-right">{tr('Giá PO', 'PO Price')}</th>
                    <th className="px-3 py-2 text-right">{tr('Giá hóa đơn', 'Bill Price')}</th>
                    <th className="px-3 py-2 text-right">{tr('Lệch giá %', 'Var %')}</th>
                    <th className="px-3 py-2">{tr('Trạng thái', 'Status')}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {matchQuery.data.lines.map((line) => (
                    <tr key={line.lineNo} className="h-[38px]">
                      <td className="px-3 py-1.5">
                        <div className="font-medium text-ink">{line.sku}</div>
                        <div className="max-w-[160px] truncate text-[11px] text-ink-muted">{line.productName}</div>
                      </td>
                      <td className="px-3 py-1.5 text-right tabular-nums">{Number(line.poQty)}</td>
                      <td className="px-3 py-1.5 text-right tabular-nums">{Number(line.grnReceivedQty)}</td>
                      <td className="px-3 py-1.5 text-right tabular-nums font-medium">{Number(line.billQty)}</td>
                      <td className="px-3 py-1.5 text-right"><CurrencyText value={line.poUnitPrice} /></td>
                      <td className="px-3 py-1.5 text-right"><CurrencyText value={line.billUnitPrice} /></td>
                      <td className="px-3 py-1.5 text-right tabular-nums">{Number(line.priceVariancePct).toFixed(2)}%</td>
                      <td className="px-3 py-1.5"><StatusIndicator status={line.lineStatus} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        ) : (
          <div className="rounded-[4px] border border-border bg-surface-muted px-4 py-6 text-center text-[12.5px] text-ink-muted">
            {tr('Chưa thể tải dữ liệu đối chiếu 3 bên cho hóa đơn này.', 'Unable to load 3-way match details for this bill.')}
          </div>
        )}
      </SlideOverDrawer>

      <ConfirmActionDialog
        open={Boolean(targetBill)}
        title={tr(`Ghi sổ hóa đơn nhà cung cấp ${targetBill?.billNo}?`, `Post Supplier Bill ${targetBill?.billNo}?`)}
        impactSummary={tr(
          'Ghi nhận bút toán cân bằng Nợ hàng về chưa hóa đơn (2020) + Nợ thuế GTGT đầu vào (1310) / Có phải trả nhà cung cấp (2010). Hóa đơn đã ghi sổ không thể chỉnh sửa hoặc xóa.',
          'Posts balanced double-entry Journal Entry (DR 2020 GRNI + DR 1310 Input VAT / CR 2010 AP). Once posted, this bill cannot be edited or deleted.',
        )}
        confirmLabel={tr('Ghi sổ hóa đơn', 'Post Bill')}
        tone="primary"
        loading={postMutation.isPending}
        onCancel={() => setTargetBill(null)}
        onConfirm={() => {
          if (targetBill) postMutation.mutate(targetBill.id)
        }}
      />
    </div>
  )
}
