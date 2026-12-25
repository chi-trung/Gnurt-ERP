import { useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import {
  Calculator,
  CheckCircle2,
  Edit3,
  Info,
  Plus,
  RotateCcw,
  Search,
  Trash2,
} from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi } from '@/api/masterdataApi'
import {
  isEndpointUnavailable,
  phase7OpsApi,
  type PriceListDto,
  type PriceTier,
  type ResolvedPriceDto,
  type SavePriceListRequest,
} from '@/api/phase7OpsApi'
import {
  CurrencyText,
  DataTable,
  PermissionGate,
  SlideOverDrawer,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { cn } from '@/lib/utils'
import { toast } from '@/stores/toastStore'

interface RuleDraft {
  key: string
  productId: string
  minQty: string
  unitPrice: string
  discountRate: string
  notes: string
}

function makeKey(): string {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function emptyRule(): RuleDraft {
  return { key: makeKey(), productId: '', minQty: '1', unitPrice: '0', discountRate: '0', notes: '' }
}

const TIER_CLASS: Record<string, string> = {
  RETAIL: 'border-border-strong bg-surface-muted text-ink-secondary',
  WHOLESALE: 'border-brand/30 bg-brand-subtle text-brand',
  VIP: 'border-status-closed/30 bg-[#f0fdfa] text-status-closed',
}

function TierTag({ tier }: { tier: string }) {
  const tr = useTr()
  const label =
    tier === 'WHOLESALE'
      ? tr('Bán sỉ', 'WHOLESALE')
      : tier === 'VIP'
        ? tr('VIP', 'VIP')
        : tr('Bán lẻ', 'RETAIL')
  return (
    <span
      className={cn(
        'inline-flex items-center rounded-[3px] border px-1.5 py-0.5 text-[10.5px] font-semibold uppercase tracking-wide',
        TIER_CLASS[tier] ?? TIER_CLASS.RETAIL,
      )}
    >
      {label}
    </span>
  )
}

export function PriceListsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()

  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [tierFilter, setTierFilter] = useState('')
  const [activeFilter, setActiveFilter] = useState('')

  // Price Resolver bar state
  const [resCustomerId, setResCustomerId] = useState('')
  const [resProductId, setResProductId] = useState('')
  const [resQty, setResQty] = useState('10')
  const [resDate, setResDate] = useState(() => dayjs().format('YYYY-MM-DD'))
  const [resolved, setResolved] = useState<ResolvedPriceDto | null>(null)
  const [resolveError, setResolveError] = useState<string | null>(null)
  const [resolvePending, setResolvePending] = useState(false)

  // Create/Edit drawer state
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [editing, setEditing] = useState<PriceListDto | null>(null)
  const [code, setCode] = useState('')
  const [name, setName] = useState('')
  const [tier, setTier] = useState<PriceTier>('WHOLESALE')
  const [currency, setCurrency] = useState('VND')
  const [effectiveFrom, setEffectiveFrom] = useState(() => dayjs().format('YYYY-MM-DD'))
  const [effectiveTo, setEffectiveTo] = useState('')
  const [isActive, setIsActive] = useState(true)
  const [rules, setRules] = useState<RuleDraft[]>([emptyRule()])
  const [formError, setFormError] = useState<string | null>(null)

  const query = useQuery({
    queryKey: ['sales', 'price-lists', { page, size, search, tierFilter, activeFilter }],
    queryFn: () =>
      phase7OpsApi.listPriceLists({
        page,
        size,
        search: search.trim() || undefined,
        tier: tierFilter || undefined,
        isActive: activeFilter === '' ? undefined : activeFilter === 'true',
      }),
    retry: false,
  })

  const customersQuery = useQuery({
    queryKey: ['masterdata', 'customers', 'active-options'],
    queryFn: () => masterdataApi.listCustomers({ page: 0, size: 150, isActive: true }),
    staleTime: 60_000,
    retry: false,
  })

  const productsQuery = useQuery({
    queryKey: ['masterdata', 'products', 'active-options'],
    queryFn: () => masterdataApi.listProducts({ page: 0, size: 200, isActive: true }),
    staleTime: 60_000,
    retry: false,
  })

  const customers = customersQuery.data?.items ?? []
  const products = productsQuery.data?.items ?? []

  const resolveMutation = useMutation({
    mutationFn: () => {
      const qtyNum = Number(resQty)
      if (!resCustomerId || !resProductId || !Number.isFinite(qtyNum) || qtyNum <= 0) {
        throw new Error(
          tr(
            'Chọn khách hàng, sản phẩm và số lượng > 0.',
            'Select customer, product, and qty > 0.',
          ),
        )
      }
      return phase7OpsApi.resolvePrice({
        customerId: resCustomerId,
        productId: resProductId,
        qty: qtyNum,
        asOfDate: resDate || undefined,
      })
    },
    onSuccess: (data) => {
      setResolved(data)
      setResolveError(null)
      setResolvePending(false)
    },
    onError: (err) => {
      setResolved(null)
      if (isEndpointUnavailable(err)) {
        setResolvePending(true)
        setResolveError(null)
      } else {
        setResolvePending(false)
        setResolveError(
          err instanceof Error && !('response' in err)
            ? err.message
            : extractApiErrorMessage(err).message,
        )
      }
    },
  })

  const saveMutation = useMutation({
    mutationFn: (payload: SavePriceListRequest) =>
      editing
        ? phase7OpsApi.updatePriceList(editing.id, payload)
        : phase7OpsApi.createPriceList(payload),
    onSuccess: (saved) => {
      queryClient.invalidateQueries({ queryKey: ['sales', 'price-lists'] })
      setDrawerOpen(false)
      toast.success(
        editing
          ? tr('Đã cập nhật bảng giá', 'Price list updated')
          : tr('Đã tạo bảng giá B2B', 'B2B Price list created'),
        `${saved.code} — ${saved.name}`,
      )
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const openCreate = () => {
    setEditing(null)
    setCode('')
    setName('')
    setTier('WHOLESALE')
    setCurrency('VND')
    setEffectiveFrom(dayjs().format('YYYY-MM-DD'))
    setEffectiveTo('')
    setIsActive(true)
    setRules([emptyRule()])
    setFormError(null)
    setDrawerOpen(true)
  }

  const openEdit = (pl: PriceListDto) => {
    setEditing(pl)
    setCode(pl.code)
    setName(pl.name)
    setTier(pl.tier)
    setCurrency(pl.currency || 'VND')
    setEffectiveFrom(pl.effectiveFrom)
    setEffectiveTo(pl.effectiveTo ?? '')
    setIsActive(pl.isActive)
    setRules(
      pl.rules && pl.rules.length > 0
        ? pl.rules.map((r) => ({
            key: makeKey(),
            productId: r.productId,
            minQty: String(r.minQty),
            unitPrice: String(r.unitPrice),
            discountRate: String(r.discountRate ?? 0),
            notes: r.notes ?? '',
          }))
        : [emptyRule()],
    )
    setFormError(null)
    setDrawerOpen(true)
  }

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    setFormError(null)
    if (!code.trim() || !name.trim()) {
      setFormError(tr('Vui lòng nhập mã và tên bảng giá.', 'Code and name are required.'))
      return
    }
    if (!effectiveFrom) {
      setFormError(tr('Vui lòng chọn ngày hiệu lực từ.', 'Effective from date is required.'))
      return
    }
    if (effectiveTo && effectiveTo < effectiveFrom) {
      setFormError(
        tr(
          'Ngày kết thúc phải lớn hơn hoặc bằng ngày bắt đầu.',
          'Effective to date must be on or after effective from.',
        ),
      )
      return
    }

    const parsedRules: SavePriceListRequest['rules'] = []
    for (let i = 0; i < rules.length; i += 1) {
      const r = rules[i]
      if (!r.productId) {
        setFormError(tr(`Quy tắc ${i + 1}: chưa chọn sản phẩm.`, `Rule ${i + 1}: select a product.`))
        return
      }
      const minQty = Number(r.minQty)
      const unitPrice = Number(r.unitPrice)
      const discountRate = r.discountRate === '' ? 0 : Number(r.discountRate)
      if (!Number.isFinite(minQty) || minQty <= 0) {
        setFormError(tr(`Quy tắc ${i + 1}: SL tối thiểu phải > 0.`, `Rule ${i + 1}: min qty must be > 0.`))
        return
      }
      if (!Number.isFinite(unitPrice) || unitPrice < 0) {
        setFormError(tr(`Quy tắc ${i + 1}: đơn giá phải >= 0.`, `Rule ${i + 1}: unit price must be >= 0.`))
        return
      }
      if (!Number.isFinite(discountRate) || discountRate < 0 || discountRate > 100) {
        setFormError(
          tr(`Quy tắc ${i + 1}: chiết khấu 0–100%.`, `Rule ${i + 1}: discount must be 0–100%.`),
        )
        return
      }
      parsedRules.push({
        productId: r.productId,
        minQty,
        unitPrice,
        discountRate,
        notes: r.notes.trim() || undefined,
      })
    }

    saveMutation.mutate({
      code: code.trim().toUpperCase(),
      name: name.trim(),
      tier,
      currency,
      effectiveFrom,
      effectiveTo: effectiveTo || null,
      isActive,
      rules: parsedRules,
      version: editing?.version,
    })
  }

  const items = query.data?.items ?? []
  const endpointPending = query.error ? isEndpointUnavailable(query.error) : false
  const parsedError = query.error && !endpointPending ? extractApiErrorMessage(query.error) : null

  const columns = useMemo<ColumnDef<PriceListDto>[]>(
    () => [
      {
        accessorKey: 'code',
        header: tr('Mã bảng giá', 'Code'),
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.code}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'name',
        header: tr('Tên bảng giá', 'Name'),
        cell: ({ row }) => (
          <span
            className="block max-w-[240px] truncate font-medium text-ink"
            title={row.original.name}
          >
            {row.original.name}
          </span>
        ),
        meta: { minWidth: 200 },
      },
      {
        accessorKey: 'tier',
        header: tr('Hạng KH', 'Tier'),
        cell: ({ row }) => <TierTag tier={row.original.tier} />,
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'currency',
        header: tr('Tiền tệ', 'Currency'),
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.currency}
          </span>
        ),
        meta: { minWidth: 80 },
      },
      {
        id: 'effectiveWindow',
        header: tr('Hiệu lực', 'Effective Window'),
        cell: ({ row }) => (
          <span className="whitespace-nowrap text-[12px] tabular-nums text-ink-secondary">
            {row.original.effectiveFrom} → {row.original.effectiveTo ?? '∞'}
          </span>
        ),
        meta: { minWidth: 190 },
      },
      {
        accessorKey: 'ruleCount',
        header: tr('Số bậc giá', 'Rules'),
        cell: ({ row }) => (
          <span className="tabular-nums font-medium text-ink">
            {row.original.ruleCount ?? row.original.rules?.length ?? 0}
          </span>
        ),
        meta: { minWidth: 90, align: 'right' },
      },
      {
        accessorKey: 'isActive',
        header: tr('Trạng thái', 'Status'),
        cell: ({ row }) => (
          <StatusIndicator status={row.original.isActive ? 'ACTIVE' : 'INACTIVE'} />
        ),
        meta: { minWidth: 140 },
      },
      {
        id: 'actions',
        header: tr('Thao tác', 'Actions'),
        enableSorting: false,
        cell: ({ row }) => (
          <PermissionGate permission="sales:quotation:write">
            <Button size="xs" variant="secondary" onClick={() => openEdit(row.original)}>
              <Edit3 className="h-3 w-3" strokeWidth={1.7} />
              {tr('Sửa', 'Edit')}
            </Button>
          </PermissionGate>
        ),
        meta: { minWidth: 88, align: 'right' },
      },
    ],
    [tr],
  )

  const computedNetPrice = useMemo(() => {
    if (!resolved) return null
    if (resolved.finalUnitPrice !== undefined && resolved.finalUnitPrice !== null) {
      return Number(resolved.finalUnitPrice)
    }
    const base = Number(resolved.unitPrice)
    const disc = Number(resolved.discountRate ?? 0)
    if (!Number.isFinite(base)) return null
    return base * (1 - (Number.isFinite(disc) ? disc : 0) / 100)
  }, [resolved])

  return (
    <div className="min-w-0 space-y-4">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Bảng giá B2B & Chiết khấu bậc', 'B2B Price Lists & Volume Discounts')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Quản lý giá theo hạng khách hàng (Bán lẻ, Bán sỉ, VIP), số lượng tối thiểu và khung ngày hiệu lực.',
              'Manage customer-tier pricing (RETAIL, WHOLESALE, VIP), volume breaks, and effective date windows.',
            )}
          </p>
        </div>

        <PermissionGate permission="sales:quotation:write">
          <Button variant="primary" onClick={openCreate}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo bảng giá', 'New Price List')}
          </Button>
        </PermissionGate>
      </div>

      {/* Calm sapphire notice if backend endpoint not yet live */}
      {endpointPending && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-[4px] border border-brand/25 bg-brand-subtle/70 px-3.5 py-2.5 text-[12.5px] text-ink-secondary">
          <div className="flex min-w-0 items-center gap-2">
            <Info className="h-4 w-4 shrink-0 text-brand" strokeWidth={1.7} />
            <span>
              <strong className="font-medium text-ink">
                {tr(
                  'API bảng giá B2B chưa sẵn sàng trên máy chủ.',
                  'B2B Price Lists API is not live yet.',
                )}
              </strong>{' '}
              {tr(
                'Sẵn sàng kết nối /api/v1/sales/price-lists ngay khi backend Phase 7 hoàn tất.',
                'Ready to connect to /api/v1/sales/price-lists once Phase 7 backend is deployed.',
              )}
            </span>
          </div>
          <Button size="xs" variant="secondary" onClick={() => query.refetch()}>
            <RotateCcw className="h-3 w-3" strokeWidth={1.7} />
            {tr('Thử lại', 'Retry')}
          </Button>
        </div>
      )}

      {/* Interactive Price Resolver Bar */}
      <div className="rounded-[4px] border border-border bg-surface p-3.5">
        <div className="mb-2.5 flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <Calculator className="h-4 w-4 text-brand" strokeWidth={1.7} />
            <h2 className="text-[13px] font-semibold text-ink">
              {tr('Công cụ tra cứu giá áp dụng', 'Interactive Price Resolver')}
            </h2>
          </div>
          <span className="text-[11px] text-ink-muted">
            GET /api/v1/sales/price-lists/resolve
          </span>
        </div>

        <div className="grid grid-cols-1 gap-2 sm:grid-cols-12">
          <select
            value={resCustomerId}
            onChange={(e) => setResCustomerId(e.target.value)}
            aria-label={tr('Khách hàng tra cứu', 'Customer to resolve')}
            className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12px] focus:border-brand focus:outline-none sm:col-span-4"
          >
            <option value="">{tr('Chọn khách hàng...', 'Select customer...')}</option>
            {customers.map((c) => (
              <option key={c.id} value={c.id}>
                {c.code} — {c.name}
              </option>
            ))}
          </select>

          <select
            value={resProductId}
            onChange={(e) => setResProductId(e.target.value)}
            aria-label={tr('Sản phẩm tra cứu', 'Product to resolve')}
            className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12px] focus:border-brand focus:outline-none sm:col-span-4"
          >
            <option value="">{tr('Chọn sản phẩm...', 'Select product...')}</option>
            {products.map((p) => (
              <option key={p.id} value={p.id}>
                {p.sku} — {p.name}
              </option>
            ))}
          </select>

          <input
            type="number"
            min={0.0001}
            step="any"
            value={resQty}
            onChange={(e) => setResQty(e.target.value)}
            placeholder={tr('SL', 'Qty')}
            aria-label={tr('Số lượng tra cứu', 'Quantity to resolve')}
            className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none sm:col-span-1"
          />

          <input
            type="date"
            value={resDate}
            onChange={(e) => setResDate(e.target.value)}
            aria-label={tr('Ngày áp dụng', 'As-of date')}
            className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] tabular-nums focus:border-brand focus:outline-none sm:col-span-2"
          />

          <Button
            variant="primary"
            className="h-[32px] sm:col-span-1"
            loading={resolveMutation.isPending}
            onClick={() => resolveMutation.mutate()}
          >
            {tr('Tra giá', 'Resolve')}
          </Button>
        </div>

        {resolvePending && (
          <div className="mt-2.5 flex items-center gap-2 rounded-[3px] border border-brand/25 bg-brand-subtle/60 px-3 py-2 text-[12px] text-ink-secondary">
            <Info className="h-3.5 w-3.5 shrink-0 text-brand" strokeWidth={1.7} />
            <span>
              {tr(
                'Endpoint tra cứu giá chưa được triển khai trên backend.',
                'Price resolver endpoint is not yet deployed on the backend.',
              )}
            </span>
          </div>
        )}

        {resolveError && (
          <div className="mt-2.5 rounded-[3px] border border-status-danger/30 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
            {resolveError}
          </div>
        )}

        {resolved && (
          <div
            className={cn(
              'mt-2.5 flex flex-wrap items-center justify-between gap-3 rounded-[3px] border px-3 py-2 text-[12px]',
              resolved.matched
                ? 'border-status-success/30 bg-[#ecfdf5]/60'
                : 'border-border bg-canvas/70',
            )}
          >
            <div className="flex flex-wrap items-center gap-2.5">
              {resolved.matched ? (
                <span className="inline-flex items-center gap-1 font-medium text-status-success">
                  <CheckCircle2 className="h-3.5 w-3.5" strokeWidth={1.8} />
                  {tr('Khớp bảng giá', 'Matched')}
                </span>
              ) : (
                <span className="inline-flex items-center gap-1 font-medium text-ink-secondary">
                  <Info className="h-3.5 w-3.5 text-brand" strokeWidth={1.7} />
                  {tr('Dùng giá niêm yết gốc', 'Fallback to base product price')}
                </span>
              )}
              {resolved.priceListCode && (
                <span className="font-mono text-[11.5px] font-medium text-brand">
                  {resolved.priceListCode}
                </span>
              )}
              {resolved.tier && <TierTag tier={resolved.tier} />}
              {resolved.minQty !== undefined && resolved.minQty !== null && (
                <span className="tabular-nums text-ink-secondary">
                  {tr('SL tối thiểu:', 'Min Qty:')} <strong>{resolved.minQty}</strong>
                </span>
              )}
            </div>

            <div className="flex flex-wrap items-center gap-4 tabular-nums">
              <span className="text-ink-secondary">
                {tr('Đơn giá:', 'Unit Price:')}{' '}
                <CurrencyText
                  value={resolved.unitPrice}
                  currency={resolved.currency === 'USD' ? 'USD' : 'VND'}
                />
              </span>
              <span className="text-ink-secondary">
                {tr('Chiết khấu:', 'Discount:')}{' '}
                <strong className="text-ink">{Number(resolved.discountRate ?? 0)}%</strong>
              </span>
              {computedNetPrice !== null && (
                <span className="text-ink">
                  {tr('Giá sau CK:', 'Net Price:')}{' '}
                  <CurrencyText
                    value={computedNetPrice}
                    currency={resolved.currency === 'USD' ? 'USD' : 'VND'}
                    className="font-semibold text-brand"
                  />
                </span>
              )}
            </div>
          </div>
        )}
      </div>

      {/* Filters */}
      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <div className="relative min-w-[200px] flex-1 sm:max-w-[280px]">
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
            placeholder={tr('Tìm mã hoặc tên bảng giá...', 'Search code or name...')}
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] focus:border-brand focus:outline-none"
          />
        </div>

        <select
          value={tierFilter}
          onChange={(e) => {
            setTierFilter(e.target.value)
            setPage(0)
          }}
          aria-label={tr('Lọc theo hạng khách hàng', 'Filter by tier')}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
        >
          <option value="">{tr('Tất cả hạng KH', 'All tiers')}</option>
          <option value="RETAIL">{tr('Bán lẻ (RETAIL)', 'RETAIL')}</option>
          <option value="WHOLESALE">{tr('Bán sỉ (WHOLESALE)', 'WHOLESALE')}</option>
          <option value="VIP">VIP</option>
        </select>

        <select
          value={activeFilter}
          onChange={(e) => {
            setActiveFilter(e.target.value)
            setPage(0)
          }}
          aria-label={tr('Lọc trạng thái hoạt động', 'Filter by active status')}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
        >
          <option value="">{tr('Tất cả trạng thái', 'All statuses')}</option>
          <option value="true">{tr('Đang hoạt động', 'Active')}</option>
          <option value="false">{tr('Ngừng hoạt động', 'Inactive')}</option>
        </select>

        {(search || tierFilter || activeFilter) && (
          <Button
            size="sm"
            variant="ghost"
            onClick={() => {
              setSearch('')
              setTierFilter('')
              setActiveFilter('')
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
        emptyTitle={tr('Chưa có bảng giá B2B nào.', 'No B2B price lists found.')}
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

      {/* Create / Edit SlideOverDrawer */}
      <SlideOverDrawer
        open={drawerOpen}
        size="lg"
        title={
          editing
            ? tr(`Chỉnh sửa bảng giá ${editing.code}`, `Edit Price List ${editing.code}`)
            : tr('Tạo bảng giá B2B mới', 'New B2B Price List')
        }
        subtitle={tr(
          'Hệ thống sẽ từ chối (409) các bậc giá trùng sản phẩm & số lượng tối thiểu trong khoảng ngày chồng lấn.',
          'Overlapping active rules for the same (product, minQty) window are rejected with 409.',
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
              form="price-list-form"
              loading={saveMutation.isPending}
            >
              {editing ? tr('Cập nhật', 'Save Changes') : tr('Tạo bảng giá', 'Create Price List')}
            </Button>
          </>
        }
      >
        <form id="price-list-form" onSubmit={handleSubmit} className="space-y-4">
          {formError && (
            <div className="rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
              {formError}
            </div>
          )}

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Mã bảng giá', 'Code')} <span className="text-status-danger">*</span>
              </label>
              <input
                type="text"
                disabled={Boolean(editing)}
                value={code}
                onChange={(e) => setCode(e.target.value)}
                placeholder="PL-VIP-2026"
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 font-mono text-[12.5px] uppercase focus:border-brand focus:outline-none disabled:bg-canvas"
              />
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Hạng khách hàng', 'Tier')} <span className="text-status-danger">*</span>
              </label>
              <select
                value={tier}
                onChange={(e) => setTier(e.target.value as PriceTier)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
              >
                <option value="RETAIL">{tr('Bán lẻ (RETAIL)', 'RETAIL')}</option>
                <option value="WHOLESALE">{tr('Bán sỉ (WHOLESALE)', 'WHOLESALE')}</option>
                <option value="VIP">VIP</option>
              </select>
            </div>

            <div className="sm:col-span-2">
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Tên bảng giá', 'Name')} <span className="text-status-danger">*</span>
              </label>
              <input
                type="text"
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder={tr('VD: Bảng giá đại lý sỉ Q4/2026', 'e.g., Q4 2026 Wholesale Tier')}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
              />
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Hiệu lực từ', 'Effective From')} <span className="text-status-danger">*</span>
              </label>
              <input
                type="date"
                value={effectiveFrom}
                onChange={(e) => setEffectiveFrom(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums focus:border-brand focus:outline-none"
              />
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Hiệu lực đến', 'Effective To')}
              </label>
              <input
                type="date"
                value={effectiveTo}
                onChange={(e) => setEffectiveTo(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums focus:border-brand focus:outline-none"
              />
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Tiền tệ', 'Currency')}
              </label>
              <select
                value={currency}
                onChange={(e) => setCurrency(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
              >
                <option value="VND">VND</option>
                <option value="USD">USD</option>
              </select>
            </div>

            <div className="flex items-end pb-1.5">
              <label className="inline-flex cursor-pointer items-center gap-2 text-[12.5px] text-ink">
                <input
                  type="checkbox"
                  checked={isActive}
                  onChange={(e) => setIsActive(e.target.checked)}
                  className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
                />
                {tr('Đang hoạt động', 'Active')}
              </label>
            </div>
          </div>

          <div className="space-y-2 border-t border-border pt-3">
            <div className="flex items-center justify-between">
              <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
                {tr(`Bậc giá & chiết khấu (${rules.length})`, `Pricing Rules (${rules.length})`)}
              </span>
              <Button
                size="xs"
                variant="secondary"
                onClick={() => setRules((prev) => [...prev, emptyRule()])}
              >
                <Plus className="h-3 w-3" strokeWidth={1.8} />
                {tr('Thêm bậc giá', 'Add Rule')}
              </Button>
            </div>

            <div className="space-y-2">
              {rules.map((r, idx) => (
                <div
                  key={r.key}
                  className="space-y-2 rounded-[4px] border border-border bg-canvas/40 p-2.5"
                >
                  <div className="flex items-center gap-2">
                    <span className="w-5 shrink-0 font-mono text-[11px] text-ink-muted">
                      #{idx + 1}
                    </span>
                    <select
                      value={r.productId}
                      onChange={(e) => {
                        const prod = products.find((p) => p.id === e.target.value)
                        setRules((prev) =>
                          prev.map((item) =>
                            item.key === r.key
                              ? {
                                  ...item,
                                  productId: e.target.value,
                                  unitPrice:
                                    prod && Number(item.unitPrice) === 0
                                      ? String(prod.salePrice)
                                      : item.unitPrice,
                                }
                              : item,
                          ),
                        )
                      }}
                      className="h-[32px] min-w-0 flex-1 rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] focus:border-brand focus:outline-none"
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
                      disabled={rules.length <= 1}
                      onClick={() => setRules((prev) => prev.filter((item) => item.key !== r.key))}
                      aria-label={tr('Xóa bậc giá', 'Remove rule')}
                      className="rounded-[2px] p-1 text-ink-muted hover:bg-surface-muted hover:text-status-danger disabled:opacity-30"
                    >
                      <Trash2 className="h-3.5 w-3.5" strokeWidth={1.6} />
                    </button>
                  </div>

                  <div className="grid grid-cols-3 gap-2">
                    <label className="space-y-0.5">
                      <span className="block text-[10.5px] text-ink-muted">
                        {tr('SL tối thiểu', 'Min Qty')}
                      </span>
                      <input
                        type="number"
                        min={0.0001}
                        step="any"
                        value={r.minQty}
                        onChange={(e) =>
                          setRules((prev) =>
                            prev.map((item) =>
                              item.key === r.key ? { ...item, minQty: e.target.value } : item,
                            ),
                          )
                        }
                        className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                      />
                    </label>
                    <label className="space-y-0.5">
                      <span className="block text-[10.5px] text-ink-muted">
                        {tr('Đơn giá', 'Unit Price')}
                      </span>
                      <input
                        type="number"
                        min={0}
                        step="any"
                        value={r.unitPrice}
                        onChange={(e) =>
                          setRules((prev) =>
                            prev.map((item) =>
                              item.key === r.key ? { ...item, unitPrice: e.target.value } : item,
                            ),
                          )
                        }
                        className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                      />
                    </label>
                    <label className="space-y-0.5">
                      <span className="block text-[10.5px] text-ink-muted">
                        {tr('Chiết khấu %', 'Discount %')}
                      </span>
                      <input
                        type="number"
                        min={0}
                        max={100}
                        step="any"
                        value={r.discountRate}
                        onChange={(e) =>
                          setRules((prev) =>
                            prev.map((item) =>
                              item.key === r.key ? { ...item, discountRate: e.target.value } : item,
                            ),
                          )
                        }
                        className="h-[30px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                      />
                    </label>
                  </div>
                </div>
              ))}
            </div>
          </div>
        </form>
      </SlideOverDrawer>
    </div>
  )
}
