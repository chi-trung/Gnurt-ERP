import { useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Check, Plus, RotateCcw, Search, Trash2, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi } from '@/api/masterdataApi'
import { salesApi, type SalesOrderDto, type SaveSalesOrderRequest } from '@/api/salesApi'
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

interface OrderLineDraft {
  key: string
  productId: string
  orderedQty: string
  unitPrice: string
  discountRate: string
  taxRate: string
}

function makeOrderLineKey(): string {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function createEmptyOrderLine(): OrderLineDraft {
  return {
    key: makeOrderLineKey(),
    productId: '',
    orderedQty: '1',
    unitPrice: '0',
    discountRate: '0',
    taxRate: '10',
  }
}

export function SalesOrdersPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [bulkMode, setBulkMode] = useState<'approve' | 'reject' | null>(null)
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [customerId, setCustomerId] = useState('')
  const [warehouseId, setWarehouseId] = useState('')
  const [orderDate, setOrderDate] = useState(() => dayjs().format('YYYY-MM-DD'))
  const [expectedDeliveryDate, setExpectedDeliveryDate] = useState(() => dayjs().add(7, 'day').format('YYYY-MM-DD'))
  const [notes, setNotes] = useState('')
  const [lines, setLines] = useState<OrderLineDraft[]>(() => [createEmptyOrderLine()])
  const [formError, setFormError] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['sales', 'orders', { page, size, search, status }],
    queryFn: () => salesApi.listOrders({ page, size, search: search.trim() || undefined, status: status || undefined }),
    retry: false,
  })

  const customersQuery = useQuery({
    queryKey: ['masterdata', 'customers', 'lookup-active'],
    queryFn: () => masterdataApi.listCustomers({ page: 0, size: 100, isActive: true }),
    enabled: drawerOpen,
    staleTime: 60_000,
  })

  const warehousesQuery = useQuery({
    queryKey: ['masterdata', 'warehouses', 'lookup'],
    queryFn: masterdataApi.listWarehouses,
    enabled: drawerOpen,
    staleTime: 60_000,
  })

  const productsQuery = useQuery({
    queryKey: ['masterdata', 'products', 'lookup-active'],
    queryFn: () => masterdataApi.listProducts({ page: 0, size: 100, isActive: true }),
    enabled: drawerOpen,
    staleTime: 60_000,
  })

  const customers = customersQuery.data?.items ?? []
  const warehouses = (warehousesQuery.data ?? []).filter((w) => w.isActive)
  const products = productsQuery.data?.items ?? []

  const createMutation = useMutation({
    mutationFn: (payload: SaveSalesOrderRequest) => salesApi.createOrder(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['sales', 'orders'] })
      setDrawerOpen(false)
      setFormError(null)
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const handleOpenCreate = () => {
    setCustomerId('')
    setWarehouseId('')
    setOrderDate(dayjs().format('YYYY-MM-DD'))
    setExpectedDeliveryDate(dayjs().add(7, 'day').format('YYYY-MM-DD'))
    setNotes('')
    setLines([createEmptyOrderLine()])
    setFormError(null)
    setDrawerOpen(true)
  }

  const updateLine = (key: string, patch: Partial<OrderLineDraft>) => {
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
      const qty = Number(line.orderedQty) || 0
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

  const handleSubmitCreate = (e: FormEvent) => {
    e.preventDefault()
    if (!customerId) {
      setFormError(tr('Vui lòng chọn khách hàng.', 'Please select a customer.'))
      return
    }
    if (!warehouseId) {
      setFormError(tr('Vui lòng chọn kho xuất hàng.', 'Please select a warehouse.'))
      return
    }
    if (!orderDate) {
      setFormError(tr('Vui lòng chọn ngày đặt hàng.', 'Please select an order date.'))
      return
    }
    if (lines.length === 0) {
      setFormError(tr('Cần ít nhất một dòng sản phẩm.', 'At least one sales order line is required.'))
      return
    }

    const parsedLines: SaveSalesOrderRequest['lines'] = []
    for (let i = 0; i < lines.length; i += 1) {
      const line = lines[i]
      const orderedQty = Number(line.orderedQty)
      const unitPrice = Number(line.unitPrice)
      const discountRate = line.discountRate === '' ? 0 : Number(line.discountRate)
      const taxRate = line.taxRate === '' ? 0 : Number(line.taxRate)
      if (!line.productId) {
        setFormError(tr(`Dòng ${i + 1}: chưa chọn sản phẩm.`, `Line ${i + 1}: please select a product.`))
        return
      }
      if (!Number.isFinite(orderedQty) || orderedQty <= 0) {
        setFormError(tr(`Dòng ${i + 1}: số lượng phải lớn hơn 0.`, `Line ${i + 1}: ordered quantity must be greater than zero.`))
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
        orderedQty,
        unitPrice,
        discountRate,
        taxRate,
      })
    }

    setFormError(null)
    createMutation.mutate({
      customerId,
      warehouseId,
      orderDate,
      expectedDeliveryDate: expectedDeliveryDate || undefined,
      notes: notes.trim() || undefined,
      lines: parsedLines,
    })
  }

  const items = query.data?.items ?? []
  const selectedRows = items.filter((r) => Boolean(rowSelection[r.id]))
  const eligibleRows = selectedRows.filter((r) => r.status === 'PENDING_APPROVAL')
  const skippedCount = selectedRows.length - eligibleRows.length

  const bulkMutation = useMutation({
    mutationFn: async ({ mode, reason }: { mode: 'approve' | 'reject'; reason?: string }) => {
      await Promise.allSettled(
        eligibleRows.map((so) =>
          mode === 'approve' ? salesApi.approveOrder(so.id, reason) : salesApi.rejectOrder(so.id, reason ?? ''),
        ),
      )
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['sales', 'orders'] })
      setRowSelection({})
      setBulkMode(null)
    },
  })

  const columns = useMemo<ColumnDef<SalesOrderDto>[]>(
    () => [
      {
        id: 'select',
        header: ({ table }) => (
          <input
            type="checkbox"
            checked={table.getIsAllPageRowsSelected()}
            onChange={table.getToggleAllPageRowsSelectedHandler()}
            aria-label={tr('Chọn tất cả đơn đặt bán', 'Select all sales orders')}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        cell: ({ row }) => (
          <input
            type="checkbox"
            checked={row.getIsSelected()}
            onChange={row.getToggleSelectedHandler()}
            aria-label={tr(`Chọn ${row.original.soNo}`, `Select ${row.original.soNo}`)}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      {
        accessorKey: 'soNo',
        header: 'SO No.',
        cell: ({ row }) => <span className="font-mono text-[12px] font-medium text-brand">{row.original.soNo}</span>,
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'customerName',
        header: 'Customer',
        cell: ({ row }) => <span className="block max-w-[240px] truncate font-medium text-ink">{row.original.customerName}</span>,
        meta: { minWidth: 200 },
      },
      {
        accessorKey: 'warehouseCode',
        header: 'Warehouse',
        cell: ({ row }) => <span className="font-mono text-[11.5px] text-ink-secondary">{row.original.warehouseCode}</span>,
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'orderDate',
        header: 'Order Date',
        cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.orderDate}</span>,
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'totalAmount',
        header: 'Total (VND)',
        cell: ({ row }) => <CurrencyText value={row.original.totalAmount} />,
        meta: { minWidth: 140, align: 'right' },
      },
      {
        accessorKey: 'status',
        header: 'Status',
        cell: ({ row }) => <StatusIndicator status={row.original.status} />,
        meta: { minWidth: 160 },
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
            {tr('Đơn đặt bán hàng', 'Sales Orders')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Khi duyệt sẽ kiểm tra hạn mức công nợ khách hàng và tự giữ chỗ tồn kho.',
              'Approval checks customer credit limits and reserves available stock atomically.',
            )}
          </p>
        </div>
        <PermissionGate permission="sales:order:write">
          <Button variant="primary" onClick={handleOpenCreate}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo đơn bán mới', 'New SO')}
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
            placeholder={tr('Tìm số đơn bán hoặc khách hàng...', 'Search SO number or customer...')}
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] focus:border-brand focus:outline-none"
          />
        </div>
        <select
          value={status}
          onChange={(e) => { setStatus(e.target.value); setPage(0) }}
          aria-label={tr('Lọc theo trạng thái', 'Filter by status')}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
        >
          <option value="">{tr('Tất cả trạng thái', 'All statuses')}</option>
          <option value="DRAFT">{tr('Nháp', 'Draft')}</option>
          <option value="PENDING_APPROVAL">{tr('Chờ duyệt', 'Pending Approval')}</option>
          <option value="APPROVED">{tr('Đã duyệt', 'Approved')}</option>
          <option value="PARTIALLY_DELIVERED">{tr('Giao 1 phần', 'Partially Delivered')}</option>
          <option value="DELIVERED">{tr('Đã giao đủ', 'Delivered')}</option>
          <option value="CANCELLED">{tr('Đã hủy', 'Cancelled')}</option>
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
          `${eligibleRows.length} hợp lệ${skippedCount > 0 ? `, ${skippedCount} bỏ qua` : ''}`,
          `${eligibleRows.length} eligible${skippedCount > 0 ? `, ${skippedCount} skipped` : ''}`,
        )}
        onClear={() => setRowSelection({})}
        actions={
          <PermissionGate permission="sales:order:approve">
            <Button size="xs" variant="primary" disabled={eligibleRows.length === 0} onClick={() => setBulkMode('approve')}>
              <Check className="h-3 w-3" strokeWidth={1.8} />
              {tr(`Duyệt hàng loạt (${eligibleRows.length})`, `Bulk Approve (${eligibleRows.length})`)}
            </Button>
            <Button size="xs" variant="dangerOutline" disabled={eligibleRows.length === 0} onClick={() => setBulkMode('reject')}>
              <X className="h-3 w-3" strokeWidth={1.8} />
              {tr(`Từ chối hàng loạt (${eligibleRows.length})`, `Bulk Reject (${eligibleRows.length})`)}
            </Button>
          </PermissionGate>
        }
      />

      <DataTable
        data={items}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle={tr('Chưa có đơn đặt bán hàng nào.', 'No sales orders found.')}
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: (p) => { setPage(p); setRowSelection({}) }, onPageSizeChange: (s) => { setSize(s); setPage(0); setRowSelection({}) } }}
      />

      <SlideOverDrawer
        open={drawerOpen}
        size="lg"
        title={tr('Tạo đơn đặt bán mới', 'New Sales Order')}
        subtitle={tr(
          'Tạo đơn ở trạng thái Nháp trước khi gửi duyệt và giữ chỗ tồn kho.',
          'Create a DRAFT sales order before submitting for approval and stock reservation.',
        )}
        onClose={() => {
          if (!createMutation.isPending) setDrawerOpen(false)
        }}
        footer={
          <>
            <Button variant="secondary" disabled={createMutation.isPending} onClick={() => setDrawerOpen(false)}>
              {tr('Hủy', 'Cancel')}
            </Button>
            <Button variant="primary" type="submit" form="sales-order-create-form" loading={createMutation.isPending}>
              {tr('Lưu đơn bán', 'Save Sales Order')}
            </Button>
          </>
        }
      >
        <form id="sales-order-create-form" onSubmit={handleSubmitCreate} className="space-y-4">
          {formError && (
            <div className="rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
              {formError}
            </div>
          )}

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div className="space-y-1">
              <label htmlFor="so-customer" className="block text-[12px] font-medium text-ink">
                {tr('Khách hàng', 'Customer')} <span className="text-status-danger">*</span>
              </label>
              <select
                id="so-customer"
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
              <label htmlFor="so-warehouse" className="block text-[12px] font-medium text-ink">
                {tr('Kho xuất hàng', 'Warehouse')} <span className="text-status-danger">*</span>
              </label>
              <select
                id="so-warehouse"
                required
                value={warehouseId}
                onChange={(e) => setWarehouseId(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
              >
                <option value="">
                  {warehousesQuery.isLoading
                    ? tr('Đang tải kho...', 'Loading warehouses...')
                    : tr('-- Chọn kho --', '-- Select warehouse --')}
                </option>
                {warehouses.map((w) => (
                  <option key={w.id} value={w.id}>
                    {w.code} — {w.name}
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1">
              <label htmlFor="so-date" className="block text-[12px] font-medium text-ink">
                {tr('Ngày đặt hàng', 'Order Date')} <span className="text-status-danger">*</span>
              </label>
              <input
                id="so-date"
                type="date"
                required
                value={orderDate}
                onChange={(e) => setOrderDate(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums text-ink focus:border-brand focus:outline-none"
              />
            </div>

            <div className="space-y-1">
              <label htmlFor="so-expected-date" className="block text-[12px] font-medium text-ink">
                {tr('Ngày giao dự kiến', 'Expected Delivery')}
              </label>
              <input
                id="so-expected-date"
                type="date"
                value={expectedDeliveryDate}
                onChange={(e) => setExpectedDeliveryDate(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums text-ink focus:border-brand focus:outline-none"
              />
            </div>

            <div className="space-y-1 sm:col-span-2">
              <label htmlFor="so-notes" className="block text-[12px] font-medium text-ink">
                {tr('Ghi chú', 'Notes')}
              </label>
              <input
                id="so-notes"
                type="text"
                maxLength={255}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder={tr('Hướng dẫn giao nhận hoặc ghi chú đơn hàng...', 'Delivery instructions or order notes...')}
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
                onClick={() => setLines((prev) => [...prev, createEmptyOrderLine()])}
              >
                <Plus className="h-3 w-3" strokeWidth={1.8} />
                {tr('Thêm dòng', 'Add Line')}
              </Button>
            </div>

            <div className="space-y-2">
              {lines.map((line, idx) => (
                <div key={line.key} className="space-y-2 rounded-[3px] border border-border bg-canvas/50 p-2.5">
                  <div className="flex items-center gap-2">
                    <span className="w-5 shrink-0 font-mono text-[11px] text-ink-muted">#{idx + 1}</span>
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
                      <span className="block text-[10.5px] text-ink-muted">{tr('Số lượng đặt', 'Ordered Qty')}</span>
                      <input
                        type="number"
                        min="0.0001"
                        step="any"
                        value={line.orderedQty}
                        onChange={(e) => updateLine(line.key, { orderedQty: e.target.value })}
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

      <ConfirmActionDialog
        open={bulkMode !== null}
        title={
          bulkMode === 'approve'
            ? tr(`Phê duyệt ${eligibleRows.length} đơn đặt bán?`, `Approve ${eligibleRows.length} SO(s)?`)
            : tr(`Từ chối ${eligibleRows.length} đơn đặt bán?`, `Reject ${eligibleRows.length} SO(s)?`)
        }
        impactSummary={
          bulkMode === 'approve'
            ? tr(
                'Phê duyệt sẽ kiểm tra hạn mức công nợ khách hàng và tự động giữ chỗ tồn kho khả dụng tại từng kho.',
                'Approving validates customer credit limits and reserves available stock in each warehouse.',
              )
            : tr(
                'Đơn đặt bán bị từ chối sẽ chuyển về trạng thái Từ chối kèm lý do đã ghi nhận.',
                'Rejected orders return to Rejected status with your reason logged.',
              )
        }
        confirmLabel={
          bulkMode === 'approve'
            ? tr(`Phê duyệt ${eligibleRows.length}`, `Approve ${eligibleRows.length}`)
            : tr(`Từ chối ${eligibleRows.length}`, `Reject ${eligibleRows.length}`)
        }
        tone={bulkMode === 'reject' ? 'danger' : 'primary'}
        reasonRequired={bulkMode === 'reject'}
        reasonOptional={bulkMode === 'approve'}
        loading={bulkMutation.isPending}
        onCancel={() => setBulkMode(null)}
        onConfirm={({ reason }) => {
          if (bulkMode) bulkMutation.mutate({ mode: bulkMode, reason })
        }}
      />
    </div>
  )
}
