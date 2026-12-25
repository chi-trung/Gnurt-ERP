import { useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import {
  ArrowRight,
  Barcode,
  Building2,
  ClipboardCheck,
  Info,
  PackageCheck,
  Plus,
  RotateCcw,
  Search,
  ShieldAlert,
  ShieldCheck,
  Truck,
  Warehouse,
} from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { inventoryApi } from '@/api/inventoryApi'
import { masterdataApi } from '@/api/masterdataApi'
import {
  isEndpointUnavailable,
  phase7OpsApi,
  type StockSerialDto,
  type WarrantyLookupDto,
} from '@/api/phase7OpsApi'
import {
  DataTable,
  PermissionGate,
  SlideOverDrawer,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { cn } from '@/lib/utils'
import { toast } from '@/stores/toastStore'

function SerialStatusDot({ status }: { status: string }) {
  const tr = useTr()
  const norm = status.toUpperCase()
  const meta =
    norm === 'IN_STOCK'
      ? { label: tr('Trong kho', 'In Stock'), dotClass: 'bg-status-success' }
      : norm === 'RESERVED'
        ? { label: tr('Đã giữ chỗ', 'Reserved'), dotClass: 'bg-status-info' }
        : norm === 'DELIVERED'
          ? { label: tr('Đã giao', 'Delivered'), dotClass: 'bg-status-closed' }
          : norm === 'RETURNED'
            ? { label: tr('Trả hàng', 'Returned'), dotClass: 'bg-status-warning' }
            : norm === 'DEFECTIVE'
              ? { label: tr('Lỗi / Hỏng', 'Defective'), dotClass: 'bg-status-danger' }
              : { label: status.replace(/_/g, ' '), dotClass: 'bg-status-draft' }

  return (
    <span className="inline-flex items-center gap-1.5 whitespace-nowrap text-[12.5px] text-ink">
      <span className={`h-1.5 w-1.5 shrink-0 rounded-[1px] ${meta.dotClass}`} />
      <span>{meta.label}</span>
    </span>
  )
}

function parseSerialLines(raw: string): { unique: string[]; duplicateCount: number } {
  const tokens = raw
    .split(/[\r\n,;]+/)
    .map((s) => s.trim().toUpperCase())
    .filter(Boolean)
  const seen = new Set<string>()
  const unique: string[] = []
  let duplicateCount = 0
  for (const token of tokens) {
    if (seen.has(token)) {
      duplicateCount += 1
    } else {
      seen.add(token)
      unique.push(token)
    }
  }
  return { unique, duplicateCount }
}

export function SerialWarrantyPage() {
  const tr = useTr()
  const queryClient = useQueryClient()

  // Instant warranty lookup state
  const [lookupInput, setLookupInput] = useState('')
  const [warrantyResult, setWarrantyResult] = useState<WarrantyLookupDto | null>(null)
  const [lookupError, setLookupError] = useState<string | null>(null)
  const [lookupPending, setLookupPending] = useState(false)

  // Table filter state
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [warehouseId, setWarehouseId] = useState('')
  const [status, setStatus] = useState('')

  // Register Serials drawer state
  const [registerOpen, setRegisterOpen] = useState(false)
  const [regProductId, setRegProductId] = useState('')
  const [regWarehouseId, setRegWarehouseId] = useState('')
  const [regGrnId, setRegGrnId] = useState('')
  const [regSupplierId, setRegSupplierId] = useState('')
  const [regDate, setRegDate] = useState(() => dayjs().format('YYYY-MM-DD'))
  const [regSerialText, setRegSerialText] = useState('')
  const [regNotes, setRegNotes] = useState('')
  const [regError, setRegError] = useState<string | null>(null)

  const parsedSerials = useMemo(() => parseSerialLines(regSerialText), [regSerialText])

  const query = useQuery({
    queryKey: ['inventory', 'serials', { page, size, search, warehouseId, status }],
    queryFn: () =>
      phase7OpsApi.listSerials({
        page,
        size,
        search: search.trim() || undefined,
        warehouseId: warehouseId || undefined,
        status: status || undefined,
      }),
    retry: false,
  })

  const warehousesQuery = useQuery({
    queryKey: ['masterdata', 'warehouses', 'serials'],
    queryFn: () => masterdataApi.listWarehouses(),
    staleTime: 60_000,
    retry: false,
  })

  const productsQuery = useQuery({
    queryKey: ['masterdata', 'products', 'active-options'],
    queryFn: () => masterdataApi.listProducts({ page: 0, size: 200, isActive: true }),
    enabled: registerOpen,
    staleTime: 60_000,
    retry: false,
  })

  const suppliersQuery = useQuery({
    queryKey: ['masterdata', 'suppliers', 'active-options'],
    queryFn: () => masterdataApi.listSuppliers({ page: 0, size: 200, isActive: true }),
    enabled: registerOpen,
    staleTime: 60_000,
    retry: false,
  })

  const grnsQuery = useQuery({
    queryKey: ['inventory', 'grns', 'for-serial-register'],
    queryFn: () => inventoryApi.listGrns({ page: 0, size: 100 }),
    enabled: registerOpen,
    staleTime: 60_000,
    retry: false,
  })

  const lookupMutation = useMutation({
    mutationFn: (serialNo: string) => phase7OpsApi.lookupWarranty(serialNo),
    onSuccess: (res) => {
      setWarrantyResult(res)
      setLookupError(null)
      setLookupPending(false)
    },
    onError: (err) => {
      setWarrantyResult(null)
      if (isEndpointUnavailable(err)) {
        setLookupPending(true)
        setLookupError(null)
      } else {
        setLookupPending(false)
        setLookupError(extractApiErrorMessage(err).message)
      }
    },
  })

  const registerMutation = useMutation({
    mutationFn: () => {
      if (!regProductId) {
        throw new Error(tr('Vui lòng chọn sản phẩm.', 'Please select a product.'))
      }
      if (!regWarehouseId) {
        throw new Error(tr('Vui lòng chọn kho hàng.', 'Please select a warehouse.'))
      }
      if (parsedSerials.unique.length === 0) {
        throw new Error(
          tr('Vui lòng nhập ít nhất 1 mã serial.', 'Please enter at least one serial number.'),
        )
      }
      return phase7OpsApi.registerSerials({
        productId: regProductId,
        warehouseId: regWarehouseId,
        grnId: regGrnId || undefined,
        supplierId: regSupplierId || undefined,
        receivedDate: regDate || undefined,
        serialNumbers: parsedSerials.unique,
        notes: regNotes.trim() || undefined,
      })
    },
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['inventory', 'serials'] })
      setRegisterOpen(false)
      setRegSerialText('')
      setRegNotes('')
      setRegError(null)
      toast.success(
        tr('Đã đăng ký serial thành công', 'Serial numbers registered'),
        tr(
          `Đã lưu ${res.registeredCount ?? parsedSerials.unique.length} mã serial.`,
          `Saved ${res.registeredCount ?? parsedSerials.unique.length} serial(s).`,
        ),
      )
    },
    onError: (err) => {
      setRegError(
        err instanceof Error && !('response' in err)
          ? err.message
          : extractApiErrorMessage(err).message,
      )
    },
  })

  const runLookup = (serialNo: string) => {
    const trimmed = serialNo.trim()
    if (!trimmed) {
      setLookupError(tr('Vui lòng nhập số serial để tra cứu.', 'Enter a serial number to look up.'))
      return
    }
    setLookupInput(trimmed)
    lookupMutation.mutate(trimmed)
  }

  const handleLookupSubmit = (e: FormEvent) => {
    e.preventDefault()
    runLookup(lookupInput)
  }

  const openRegister = () => {
    setRegProductId('')
    setRegWarehouseId(warehousesQuery.data?.[0]?.id ?? '')
    setRegGrnId('')
    setRegSupplierId('')
    setRegDate(dayjs().format('YYYY-MM-DD'))
    setRegSerialText('')
    setRegNotes('')
    setRegError(null)
    setRegisterOpen(true)
  }

  const items = query.data?.items ?? []
  const endpointPending = query.error ? isEndpointUnavailable(query.error) : false
  const parsedError = query.error && !endpointPending ? extractApiErrorMessage(query.error) : null

  const columns = useMemo<ColumnDef<StockSerialDto>[]>(
    () => [
      {
        accessorKey: 'serialNo',
        header: tr('Số Serial', 'Serial No.'),
        cell: ({ row }) => (
          <button
            type="button"
            onClick={() => runLookup(row.original.serialNo)}
            className="font-mono text-[12px] font-medium text-brand hover:underline"
            title={tr('Bấm để tra cứu bảo hành', 'Click to trace warranty lifecycle')}
          >
            {row.original.serialNo}
          </button>
        ),
        meta: { minWidth: 165 },
      },
      {
        id: 'product',
        header: tr('Sản phẩm', 'Product'),
        cell: ({ row }) => (
          <div className="min-w-0 max-w-[230px]">
            <p className="font-mono text-[11px] text-ink-secondary">{row.original.sku ?? '—'}</p>
            <p className="truncate text-[12px] text-ink" title={row.original.productName ?? ''}>
              {row.original.productName ?? '—'}
            </p>
          </div>
        ),
        meta: { minWidth: 195 },
      },
      {
        accessorKey: 'warehouseCode',
        header: tr('Kho', 'Warehouse'),
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.warehouseCode ?? '—'}
          </span>
        ),
        meta: { minWidth: 92 },
      },
      {
        accessorKey: 'grnNo',
        header: tr('Phiếu nhập (GRN)', 'GRN'),
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.grnNo ?? '—'}
          </span>
        ),
        meta: { minWidth: 120 },
      },
      {
        accessorKey: 'doNo',
        header: tr('Phiếu xuất (DO)', 'DO'),
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.doNo ?? '—'}
          </span>
        ),
        meta: { minWidth: 120 },
      },
      {
        accessorKey: 'customerName',
        header: tr('Khách hàng', 'Customer'),
        cell: ({ row }) => (
          <span
            className="block max-w-[180px] truncate text-ink"
            title={row.original.customerName ?? ''}
          >
            {row.original.customerName ?? '—'}
          </span>
        ),
        meta: { minWidth: 150 },
      },
      {
        accessorKey: 'warrantyEndDate',
        header: tr('Hết hạn BH', 'Warranty Expiry'),
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.warrantyEndDate ?? '—'}
          </span>
        ),
        meta: { minWidth: 118 },
      },
      {
        accessorKey: 'status',
        header: tr('Trạng thái', 'Status'),
        cell: ({ row }) => <SerialStatusDot status={row.original.status} />,
        meta: { minWidth: 120 },
      },
    ],
    [tr],
  )

  return (
    <div className="min-w-0 space-y-4">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Quản lý Serial & Tra cứu bảo hành', 'Serial Numbers & Warranty Lookup')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Truy xuất vòng đời từng thiết bị từ Nhà cung cấp → Nhập kho → Xuất kho → Bảo hành khách hàng.',
              'Trace unique hardware serials from Supplier → GRN → Warehouse → DO → Customer warranty.',
            )}
          </p>
        </div>

        <PermissionGate permission="inventory:grn:write">
          <Button variant="primary" onClick={openRegister}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Đăng ký Serial', 'Register Serials')}
          </Button>
        </PermissionGate>
      </div>

      {/* Instant Warranty Lookup Card */}
      <div className="rounded-[4px] border border-border bg-surface p-4">
        <div className="mb-2.5 flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <Barcode className="h-4 w-4 text-brand" strokeWidth={1.8} />
            <h2 className="text-[13.5px] font-semibold text-ink">
              {tr('Tra cứu bảo hành tức thời', 'Instant Warranty Lookup')}
            </h2>
          </div>
          <span className="text-[11px] text-ink-muted">
            GET /api/v1/inventory/serials/warranty/{'{serialNo}'}
          </span>
        </div>

        <form onSubmit={handleLookupSubmit} className="flex flex-wrap items-center gap-2">
          <div className="relative min-w-[220px] flex-1 sm:max-w-[420px]">
            <Search
              className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted"
              strokeWidth={1.7}
            />
            <input
              type="text"
              value={lookupInput}
              onChange={(e) => setLookupInput(e.target.value)}
              placeholder={tr(
                'Nhập hoặc quét số serial (VD: SN-LAP-2026-0001)...',
                'Enter or scan serial number (e.g., SN-LAP-2026-0001)...',
              )}
              className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 font-mono text-[12.5px] text-ink placeholder:font-sans placeholder:text-ink-muted focus:border-brand focus:outline-none"
            />
          </div>
          <Button type="submit" variant="primary" size="md" loading={lookupMutation.isPending}>
            {tr('Tra cứu', 'Lookup')}
          </Button>
          {(warrantyResult || lookupError || lookupPending) && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => {
                setWarrantyResult(null)
                setLookupError(null)
                setLookupPending(false)
                setLookupInput('')
              }}
            >
              {tr('Xóa kết quả', 'Clear')}
            </Button>
          )}
        </form>

        {lookupPending && (
          <div className="mt-3 flex items-center gap-2 rounded-[3px] border border-brand/25 bg-brand-subtle/60 px-3 py-2 text-[12px] text-ink-secondary">
            <Info className="h-4 w-4 shrink-0 text-brand" strokeWidth={1.7} />
            <span>
              {tr(
                'Endpoint tra cứu bảo hành chưa được triển khai trên backend.',
                'Warranty lookup endpoint is not yet deployed on the backend.',
              )}
            </span>
          </div>
        )}

        {lookupError && (
          <div className="mt-3 rounded-[3px] border border-status-danger/30 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
            {lookupError}
          </div>
        )}

        {warrantyResult && (
          <div className="mt-3 space-y-3 rounded-[4px] border border-border bg-canvas/50 p-3.5">
            {/* Top summary row */}
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-2.5">
              <div className="min-w-0 space-y-0.5">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-mono text-[14px] font-semibold text-brand">
                    {warrantyResult.serialNo}
                  </span>
                  <SerialStatusDot status={warrantyResult.status} />
                </div>
                <p className="text-[12.5px] text-ink-secondary">
                  {warrantyResult.sku && (
                    <span className="mr-1.5 font-mono text-ink">{warrantyResult.sku}</span>
                  )}
                  {warrantyResult.productName ?? '—'}
                </p>
              </div>

              <div className="flex flex-wrap items-center gap-3">
                <span
                  className={cn(
                    'inline-flex items-center gap-1.5 rounded-[3px] border px-2.5 py-1 text-[12px] font-semibold',
                    warrantyResult.underWarranty
                      ? 'border-status-success/35 bg-[#ecfdf5] text-status-success'
                      : 'border-status-danger/35 bg-[#fef2f2] text-status-danger',
                  )}
                >
                  {warrantyResult.underWarranty ? (
                    <ShieldCheck className="h-3.5 w-3.5" strokeWidth={1.8} />
                  ) : (
                    <ShieldAlert className="h-3.5 w-3.5" strokeWidth={1.8} />
                  )}
                  {warrantyResult.underWarranty
                    ? tr('Còn bảo hành', 'Under Warranty')
                    : tr('Hết bảo hành', 'Warranty Expired')}
                </span>
                {warrantyResult.daysRemaining !== undefined &&
                  warrantyResult.daysRemaining !== null && (
                    <span className="text-[12px] tabular-nums text-ink-secondary">
                      <strong className="font-semibold text-ink">
                        {Math.max(0, warrantyResult.daysRemaining)}
                      </strong>{' '}
                      {tr('ngày còn lại', 'days remaining')}
                    </span>
                  )}
              </div>
            </div>

            {/* Full Lifecycle Chain */}
            <div className="flex flex-wrap items-stretch gap-2">
              {[
                {
                  icon: Truck,
                  label: tr('Nhà cung cấp', 'Supplier'),
                  value: warrantyResult.supplierName ?? '—',
                  meta: null,
                },
                {
                  icon: ClipboardCheck,
                  label: tr('Phiếu nhập (GRN)', 'GRN Receipt'),
                  value: warrantyResult.grnNo ?? '—',
                  meta: warrantyResult.receivedDate,
                },
                {
                  icon: Warehouse,
                  label: tr('Kho lưu trữ', 'Warehouse'),
                  value: warrantyResult.warehouseCode ?? '—',
                  meta: warrantyResult.warehouseName,
                },
                {
                  icon: PackageCheck,
                  label: tr('Phiếu xuất (DO)', 'DO Dispatch'),
                  value: warrantyResult.doNo ?? '—',
                  meta: warrantyResult.deliveredDate,
                },
                {
                  icon: Building2,
                  label: tr('Khách hàng', 'Customer'),
                  value: warrantyResult.customerName ?? '—',
                  meta: null,
                },
                {
                  icon: warrantyResult.underWarranty ? ShieldCheck : ShieldAlert,
                  label: tr('Hết hạn bảo hành', 'Warranty Expiry'),
                  value: warrantyResult.warrantyEndDate ?? '—',
                  meta:
                    warrantyResult.warrantyMonths != null
                      ? tr(
                          `Thời hạn ${warrantyResult.warrantyMonths} tháng`,
                          `${warrantyResult.warrantyMonths}-month term`,
                        )
                      : null,
                },
              ].map((step, idx, arr) => {
                const Icon = step.icon
                return (
                  <div key={step.label} className="flex items-center gap-2">
                    <div className="min-w-[132px] rounded-[3px] border border-border bg-surface px-2.5 py-2">
                      <div className="flex items-center gap-1 text-[10.5px] font-medium uppercase tracking-wide text-ink-muted">
                        <Icon className="h-3 w-3 text-brand" strokeWidth={1.7} />
                        <span className="truncate">{step.label}</span>
                      </div>
                      <p className="mt-0.5 truncate text-[12px] font-medium text-ink" title={step.value}>
                        {step.value}
                      </p>
                      {step.meta && (
                        <p className="truncate text-[10.5px] tabular-nums text-ink-muted">
                          {step.meta}
                        </p>
                      )}
                    </div>
                    {idx < arr.length - 1 && (
                      <ArrowRight
                        className="hidden h-3.5 w-3.5 shrink-0 text-ink-muted sm:block"
                        strokeWidth={1.6}
                      />
                    )}
                  </div>
                )
              })}
            </div>
          </div>
        )}
      </div>

      {/* Calm sapphire notice for table endpoint */}
      {endpointPending && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-[4px] border border-brand/25 bg-brand-subtle/70 px-3.5 py-2.5 text-[12.5px] text-ink-secondary">
          <div className="flex min-w-0 items-center gap-2">
            <Info className="h-4 w-4 shrink-0 text-brand" strokeWidth={1.7} />
            <span>
              <strong className="font-medium text-ink">
                {tr('API danh sách Serial chưa sẵn sàng.', 'Serials API is not live yet.')}
              </strong>{' '}
              {tr(
                'Sẵn sàng kết nối /api/v1/inventory/serials ngay khi backend Phase 7 hoàn tất.',
                'Ready to connect to /api/v1/inventory/serials once Phase 7 backend is deployed.',
              )}
            </span>
          </div>
          <Button size="xs" variant="secondary" onClick={() => query.refetch()}>
            <RotateCcw className="h-3 w-3" strokeWidth={1.7} />
            {tr('Thử lại', 'Retry')}
          </Button>
        </div>
      )}

      {/* Filter Bar */}
      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <div className="relative min-w-[200px] flex-1 sm:max-w-[300px]">
          <Search
            className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted"
            strokeWidth={1.7}
          />
          <input
            type="text"
            value={search}
            onChange={(e) => {
              setSearch(e.target.value)
              setPage(0)
            }}
            placeholder={tr('Tìm serial, SKU hoặc khách hàng...', 'Search serial, SKU, or customer...')}
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] focus:border-brand focus:outline-none"
          />
        </div>

        <select
          value={warehouseId}
          onChange={(e) => {
            setWarehouseId(e.target.value)
            setPage(0)
          }}
          aria-label={tr('Lọc theo kho', 'Filter by warehouse')}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
        >
          <option value="">{tr('Tất cả kho hàng', 'All warehouses')}</option>
          {(warehousesQuery.data ?? []).map((w) => (
            <option key={w.id} value={w.id}>
              {w.code} — {w.name}
            </option>
          ))}
        </select>

        <select
          value={status}
          onChange={(e) => {
            setStatus(e.target.value)
            setPage(0)
          }}
          aria-label={tr('Lọc theo trạng thái serial', 'Filter by serial status')}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
        >
          <option value="">{tr('Tất cả trạng thái', 'All statuses')}</option>
          <option value="IN_STOCK">{tr('Trong kho', 'In Stock')}</option>
          <option value="RESERVED">{tr('Đã giữ chỗ', 'Reserved')}</option>
          <option value="DELIVERED">{tr('Đã giao', 'Delivered')}</option>
          <option value="RETURNED">{tr('Trả hàng', 'Returned')}</option>
          <option value="DEFECTIVE">{tr('Lỗi / Hỏng', 'Defective')}</option>
        </select>

        {(search || warehouseId || status) && (
          <Button
            size="sm"
            variant="ghost"
            onClick={() => {
              setSearch('')
              setWarehouseId('')
              setStatus('')
              setPage(0)
            }}
          >
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            {tr('Đặt lại', 'Reset')}
          </Button>
        )}
      </div>

      {/* DataTable */}
      <DataTable
        data={items}
        columns={columns}
        loading={query.isLoading}
        error={
          parsedError
            ? {
                code: parsedError.code,
                message: parsedError.message,
                traceId: parsedError.traceId,
                onRetry: () => query.refetch(),
              }
            : null
        }
        emptyTitle={tr('Chưa có mã serial nào được ghi nhận.', 'No serial numbers recorded yet.')}
        pagination={{
          page,
          size,
          totalElements: query.data?.totalElements ?? 0,
          totalPages: query.data?.totalPages ?? 1,
          onPageChange: setPage,
          onPageSizeChange: (s) => {
            setSize(s)
            setPage(0)
          },
        }}
      />

      {/* Register Serials SlideOverDrawer */}
      <SlideOverDrawer
        open={registerOpen}
        size="md"
        title={tr('Đăng ký số Serial nhập kho', 'Register Serial Numbers')}
        subtitle={tr(
          'Nhập hàng loạt mã serial duy nhất cho sản phẩm khi nhận hàng (GRN).',
          'Bulk-register unique serial numbers for a product upon receipt (GRN).',
        )}
        onClose={() => {
          if (!registerMutation.isPending) setRegisterOpen(false)
        }}
        footer={
          <>
            <Button
              variant="secondary"
              disabled={registerMutation.isPending}
              onClick={() => setRegisterOpen(false)}
            >
              {tr('Hủy', 'Cancel')}
            </Button>
            <Button
              variant="primary"
              loading={registerMutation.isPending}
              onClick={() => registerMutation.mutate()}
            >
              {tr(
                `Đăng ký (${parsedSerials.unique.length})`,
                `Register (${parsedSerials.unique.length})`,
              )}
            </Button>
          </>
        }
      >
        <div className="space-y-3.5">
          {regError && (
            <div className="rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
              {regError}
            </div>
          )}

          <div>
            <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
              {tr('Sản phẩm', 'Product')} <span className="text-status-danger">*</span>
            </label>
            <select
              value={regProductId}
              onChange={(e) => setRegProductId(e.target.value)}
              className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
            >
              <option value="">{tr('-- Chọn sản phẩm --', '-- Select product --')}</option>
              {(productsQuery.data?.items ?? []).map((p) => (
                <option key={p.id} value={p.id}>
                  {p.sku} — {p.name}
                </option>
              ))}
            </select>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Kho nhập', 'Warehouse')} <span className="text-status-danger">*</span>
              </label>
              <select
                value={regWarehouseId}
                onChange={(e) => setRegWarehouseId(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
              >
                <option value="">{tr('-- Chọn kho --', '-- Select warehouse --')}</option>
                {(warehousesQuery.data ?? []).map((w) => (
                  <option key={w.id} value={w.id}>
                    {w.code} — {w.name}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Ngày nhập', 'Received Date')}
              </label>
              <input
                type="date"
                value={regDate}
                onChange={(e) => setRegDate(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums focus:border-brand focus:outline-none"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Phiếu nhập GRN (Tùy chọn)', 'GRN Reference (Optional)')}
              </label>
              <select
                value={regGrnId}
                onChange={(e) => {
                  const selected = grnsQuery.data?.items.find((g) => g.id === e.target.value)
                  setRegGrnId(e.target.value)
                  if (selected?.supplierId && !regSupplierId) {
                    setRegSupplierId(selected.supplierId)
                  }
                }}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
              >
                <option value="">{tr('— Không gắn GRN —', '— None —')}</option>
                {(grnsQuery.data?.items ?? []).map((g) => (
                  <option key={g.id} value={g.id}>
                    {g.grnNo} ({g.warehouseCode})
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Nhà cung cấp (Tùy chọn)', 'Supplier (Optional)')}
              </label>
              <select
                value={regSupplierId}
                onChange={(e) => setRegSupplierId(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
              >
                <option value="">{tr('— Không chọn —', '— None —')}</option>
                {(suppliersQuery.data?.items ?? []).map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.code} — {s.name}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div>
            <div className="mb-1 flex items-center justify-between">
              <label className="text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Danh sách mã Serial', 'Serial Numbers')}{' '}
                <span className="text-status-danger">*</span>
              </label>
              <span className="text-[11px] tabular-nums text-ink-secondary">
                {parsedSerials.unique.length} {tr('hợp lệ', 'unique')}
                {parsedSerials.duplicateCount > 0 && (
                  <span className="ml-1.5 text-status-warning">
                    · {parsedSerials.duplicateCount} {tr('trùng đã lọc', 'duplicates skipped')}
                  </span>
                )}
              </span>
            </div>
            <textarea
              rows={7}
              value={regSerialText}
              onChange={(e) => setRegSerialText(e.target.value)}
              placeholder={tr(
                'Mỗi dòng một mã serial (hoặc ngăn cách bằng dấu phẩy):\nSN-LAP-2026-0001\nSN-LAP-2026-0002',
                'One serial per line (or comma-separated):\nSN-LAP-2026-0001\nSN-LAP-2026-0002',
              )}
              className="w-full rounded-[3px] border border-border-strong bg-surface px-2.5 py-2 font-mono text-[12px] text-ink placeholder:font-sans placeholder:text-ink-muted focus:border-brand focus:outline-none"
            />
          </div>

          <div>
            <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
              {tr('Ghi chú', 'Notes')}
            </label>
            <input
              type="text"
              value={regNotes}
              onChange={(e) => setRegNotes(e.target.value)}
              placeholder={tr('Lô hàng, tình trạng hộp...', 'Batch note, packaging condition...')}
              className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
            />
          </div>
        </div>
      </SlideOverDrawer>
    </div>
  )
}
