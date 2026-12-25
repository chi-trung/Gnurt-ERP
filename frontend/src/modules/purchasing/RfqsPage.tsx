import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import {
  Award,
  CheckCircle2,
  Clock,
  Info,
  Plus,
  RotateCcw,
  Scale,
  Search,
  Trash2,
} from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi } from '@/api/masterdataApi'
import {
  isEndpointUnavailable,
  phase7OpsApi,
  type CreateRfqRequest,
  type RfqBidDto,
  type RfqComparisonLineCellDto,
  type RfqDto,
} from '@/api/phase7OpsApi'
import { purchasingApi } from '@/api/purchasingApi'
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
import { cn } from '@/lib/utils'
import { useAuthStore } from '@/stores/authStore'
import { toast } from '@/stores/toastStore'

interface RfqLineDraft {
  key: string
  productId: string
  qty: string
  uomCode: string
  notes: string
}

function makeKey(): string {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function emptyRfqLine(): RfqLineDraft {
  return { key: makeKey(), productId: '', qty: '1', uomCode: '', notes: '' }
}

function toNum(v: number | string | null | undefined): number {
  const n = typeof v === 'string' ? Number(v) : (v ?? NaN)
  return Number.isFinite(n) ? n : NaN
}

function RfqStatusDot({ status }: { status: string }) {
  const tr = useTr()
  if (status.toUpperCase() === 'AWARDED') {
    return (
      <span className="inline-flex items-center gap-1.5 whitespace-nowrap text-[12.5px] text-ink">
        <span className="h-1.5 w-1.5 shrink-0 rounded-[1px] bg-status-success" />
        <span>{tr('Đã trao thầu', 'Awarded')}</span>
      </span>
    )
  }
  return <StatusIndicator status={status} />
}

export function RfqsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const canWrite = useAuthStore((s) => s.hasPermission('purchasing:po:write'))
  const canAward = useAuthStore(
    (s) => s.hasPermission('purchasing:po:approve') || s.hasPermission('purchasing:po:write'),
  )

  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')

  // Create RFQ drawer state
  const [createOpen, setCreateOpen] = useState(false)
  const [prId, setPrId] = useState('')
  const [title, setTitle] = useState('')
  const [deadlineDate, setDeadlineDate] = useState(() => dayjs().add(7, 'day').format('YYYY-MM-DD'))
  const [notes, setNotes] = useState('')
  const [lines, setLines] = useState<RfqLineDraft[]>([emptyRfqLine()])
  const [formError, setFormError] = useState<string | null>(null)

  // Bid Comparison Matrix drawer state
  const [compareRfq, setCompareRfq] = useState<RfqDto | null>(null)
  const [addBidOpen, setAddBidOpen] = useState(false)
  const [bidSupplierId, setBidSupplierId] = useState('')
  const [bidLeadTime, setBidLeadTime] = useState('7')
  const [bidPaymentTerms, setBidPaymentTerms] = useState('Net 30')
  const [bidNotes, setBidNotes] = useState('')
  const [bidPrices, setBidPrices] = useState<Record<string, { unitPrice: string; taxRate: string }>>({})
  const [bidFormError, setBidFormError] = useState<string | null>(null)

  // Award dialog state
  const [awardBid, setAwardBid] = useState<RfqBidDto | null>(null)
  const [awardWarehouseId, setAwardWarehouseId] = useState('')

  const query = useQuery({
    queryKey: ['purchasing', 'rfqs', { page, size, search, status }],
    queryFn: () =>
      phase7OpsApi.listRfqs({
        page,
        size,
        search: search.trim() || undefined,
        status: status || undefined,
      }),
    retry: false,
  })

  const approvedPrsQuery = useQuery({
    queryKey: ['purchasing', 'requisitions', 'approved-for-rfq'],
    queryFn: () => purchasingApi.listRequisitions({ page: 0, size: 100, status: 'APPROVED' }),
    enabled: createOpen,
    retry: false,
  })

  const productsQuery = useQuery({
    queryKey: ['masterdata', 'products', 'active-options'],
    queryFn: () => masterdataApi.listProducts({ page: 0, size: 200, isActive: true }),
    enabled: createOpen,
    staleTime: 60_000,
    retry: false,
  })

  const suppliersQuery = useQuery({
    queryKey: ['masterdata', 'suppliers', 'active-options'],
    queryFn: () => masterdataApi.listSuppliers({ page: 0, size: 200, isActive: true }),
    enabled: compareRfq !== null,
    staleTime: 60_000,
    retry: false,
  })

  const warehousesQuery = useQuery({
    queryKey: ['masterdata', 'warehouses', 'for-rfq-award'],
    queryFn: () => masterdataApi.listWarehouses(),
    enabled: compareRfq !== null || awardBid !== null,
    staleTime: 60_000,
    retry: false,
  })

  const comparisonQuery = useQuery({
    queryKey: ['purchasing', 'rfqs', compareRfq?.id, 'comparison'],
    queryFn: () => phase7OpsApi.getRfqComparison(compareRfq!.id),
    enabled: compareRfq !== null,
    retry: false,
  })

  const products = productsQuery.data?.items ?? []
  const approvedPrs = approvedPrsQuery.data?.items ?? []
  const suppliers = suppliersQuery.data?.items ?? []
  const warehouses = (warehousesQuery.data ?? []).filter((w) => w.isActive)

  const createMutation = useMutation({
    mutationFn: (payload: CreateRfqRequest) => phase7OpsApi.createRfq(payload),
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'rfqs'] })
      setCreateOpen(false)
      toast.success(
        tr('Đã tạo yêu cầu báo giá', 'RFQ Created'),
        created.rfqNo ? `${created.rfqNo} — ${created.title}` : created.title,
      )
    },
    onError: (err) => {
      setFormError(extractApiErrorMessage(err).message)
    },
  })

  const submitBidMutation = useMutation({
    mutationFn: async () => {
      if (!compareRfq) throw new Error('No RFQ selected')
      const comparisonLines = comparisonQuery.data?.lines ?? []
      if (!bidSupplierId) {
        throw new Error(tr('Vui lòng chọn nhà cung cấp.', 'Please select a supplier.'))
      }
      const leadDays = Number(bidLeadTime)
      if (!Number.isFinite(leadDays) || leadDays < 0) {
        throw new Error(tr('Thời gian giao hàng phải >= 0 ngày.', 'Lead time must be >= 0 days.'))
      }
      const bidLines = comparisonLines.map((ln) => {
        const entry = bidPrices[ln.rfqLineId]
        const unitPrice = Number(entry?.unitPrice ?? '0')
        const taxRate = entry?.taxRate === '' || entry?.taxRate === undefined ? 10 : Number(entry.taxRate)
        if (!Number.isFinite(unitPrice) || unitPrice <= 0) {
          throw new Error(
            tr(
              `Vui lòng nhập đơn giá > 0 cho ${ln.sku ?? ln.productName ?? 'dòng hàng'}.`,
              `Enter unit price > 0 for ${ln.sku ?? ln.productName ?? 'line item'}.`,
            ),
          )
        }
        return { rfqLineId: ln.rfqLineId, unitPrice, taxRate }
      })
      return phase7OpsApi.submitBid(compareRfq.id, {
        supplierId: bidSupplierId,
        currency: 'VND',
        leadTimeDays: Math.round(leadDays),
        paymentTerms: bidPaymentTerms.trim() || undefined,
        notes: bidNotes.trim() || undefined,
        lines: bidLines,
      })
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'rfqs'] })
      setAddBidOpen(false)
      setBidSupplierId('')
      setBidLeadTime('7')
      setBidPaymentTerms('Net 30')
      setBidNotes('')
      setBidPrices({})
      setBidFormError(null)
      toast.success(tr('Đã ghi nhận báo giá NCC', 'Supplier bid recorded'))
    },
    onError: (err) => {
      setBidFormError(
        err instanceof Error && !('response' in err)
          ? err.message
          : extractApiErrorMessage(err).message,
      )
    },
  })

  const awardMutation = useMutation({
    mutationFn: () => {
      if (!compareRfq || !awardBid) throw new Error('Missing award selection')
      const targetWh = awardWarehouseId || warehouses[0]?.id
      if (!targetWh) {
        throw new Error(tr('Vui lòng chọn kho nhận hàng.', 'Please select a receiving warehouse.'))
      }
      return phase7OpsApi.awardRfq(compareRfq.id, {
        bidId: awardBid.id,
        warehouseId: targetWh,
      })
    },
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'rfqs'] })
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'orders'] })
      setAwardBid(null)
      toast.success(
        tr('Đã trao thầu & tạo đơn mua nháp', 'RFQ awarded & Draft PO created'),
        res.poNo ? tr(`Số PO nháp: ${res.poNo}`, `Draft PO: ${res.poNo}`) : undefined,
      )
    },
    onError: (err) => {
      toast.error(
        tr('Không thể trao thầu RFQ', 'Unable to award RFQ'),
        extractApiErrorMessage(err).message,
      )
    },
  })

  const handleOpenCreate = () => {
    setPrId('')
    setTitle('')
    setDeadlineDate(dayjs().add(7, 'day').format('YYYY-MM-DD'))
    setNotes('')
    setLines([emptyRfqLine()])
    setFormError(null)
    setCreateOpen(true)
  }

  const handleSelectPr = (selectedPrId: string) => {
    setPrId(selectedPrId)
    const pr = approvedPrs.find((item) => item.id === selectedPrId)
    if (!pr) return
    if (!title.trim()) {
      setTitle(tr(`Báo giá từ ${pr.prNo}`, `RFQ from ${pr.prNo}`))
    }
    if (pr.lines && pr.lines.length > 0) {
      setLines(
        pr.lines.map((ln) => ({
          key: makeKey(),
          productId: ln.productId,
          qty: String(ln.qty),
          uomCode: '',
          notes: ln.notes ?? '',
        })),
      )
    }
  }

  const handleSubmitCreate = () => {
    setFormError(null)
    if (!title.trim()) {
      setFormError(tr('Vui lòng nhập tiêu đề yêu cầu báo giá.', 'Please enter an RFQ title.'))
      return
    }
    if (!deadlineDate) {
      setFormError(tr('Vui lòng chọn hạn nộp báo giá.', 'Please select a bid deadline date.'))
      return
    }
    const payloadLines: CreateRfqRequest['lines'] = []
    for (let i = 0; i < lines.length; i += 1) {
      const ln = lines[i]
      if (!ln.productId) {
        setFormError(tr(`Dòng ${i + 1}: chưa chọn sản phẩm.`, `Line ${i + 1}: select a product.`))
        return
      }
      const qty = Number(ln.qty)
      if (!Number.isFinite(qty) || qty <= 0) {
        setFormError(tr(`Dòng ${i + 1}: số lượng phải > 0.`, `Line ${i + 1}: qty must be > 0.`))
        return
      }
      payloadLines.push({
        productId: ln.productId,
        qty,
        uomCode: ln.uomCode.trim() || undefined,
        notes: ln.notes.trim() || undefined,
      })
    }

    createMutation.mutate({
      prId: prId || undefined,
      title: title.trim(),
      deadlineDate,
      notes: notes.trim() || undefined,
      lines: payloadLines,
    })
  }

  const handleOpenCompare = (rfq: RfqDto) => {
    setCompareRfq(rfq)
    setAddBidOpen(false)
    setBidFormError(null)
    setAwardBid(null)
    setAwardWarehouseId('')
  }

  const items = query.data?.items ?? []
  const endpointPending = query.error ? isEndpointUnavailable(query.error) : false
  const parsedError = query.error && !endpointPending ? extractApiErrorMessage(query.error) : null

  // Compute comparison highlights client-side as well if backend omits flags
  const comparison = comparisonQuery.data
  const comparisonEndpointPending = comparisonQuery.error
    ? isEndpointUnavailable(comparisonQuery.error)
    : false
  const comparisonBids = comparison?.bids ?? []
  const comparisonLines = comparison?.lines ?? []

  const shortestLeadTime = useMemo(() => {
    if (comparisonBids.length === 0) return null
    return Math.min(...comparisonBids.map((b) => b.leadTimeDays))
  }, [comparisonBids])

  const lowestTotalAmount = useMemo(() => {
    const nums = comparisonBids.map((b) => toNum(b.totalAmount)).filter(Number.isFinite)
    return nums.length > 0 ? Math.min(...nums) : null
  }, [comparisonBids])

  const stats = useMemo(() => {
    const openCount = items.filter((r) => r.status.toUpperCase() === 'OPEN').length
    const awardedCount = items.filter((r) => r.status.toUpperCase() === 'AWARDED').length
    return {
      total: query.data?.totalElements ?? items.length,
      openCount,
      awardedCount,
    }
  }, [items, query.data?.totalElements])

  const columns = useMemo<ColumnDef<RfqDto>[]>(
    () => [
      {
        accessorKey: 'rfqNo',
        header: tr('Số RFQ', 'RFQ No.'),
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.rfqNo}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'title',
        header: tr('Tiêu đề', 'Title'),
        cell: ({ row }) => (
          <span
            className="block max-w-[260px] truncate font-medium text-ink"
            title={row.original.title}
          >
            {row.original.title}
          </span>
        ),
        meta: { minWidth: 210 },
      },
      {
        accessorKey: 'prNo',
        header: tr('PR gốc', 'Source PR'),
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.prNo ?? '—'}
          </span>
        ),
        meta: { minWidth: 120 },
      },
      {
        accessorKey: 'deadlineDate',
        header: tr('Hạn nộp báo giá', 'Deadline'),
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.deadlineDate}
          </span>
        ),
        meta: { minWidth: 120 },
      },
      {
        accessorKey: 'bidCount',
        header: tr('Số báo giá', 'Bids'),
        cell: ({ row }) => (
          <span className="tabular-nums font-medium text-ink">
            {row.original.bidCount ?? row.original.bids?.length ?? 0}
          </span>
        ),
        meta: { minWidth: 90, align: 'right' },
      },
      {
        accessorKey: 'status',
        header: tr('Trạng thái', 'Status'),
        cell: ({ row }) => <RfqStatusDot status={row.original.status} />,
        meta: { minWidth: 135 },
      },
      {
        id: 'actions',
        header: tr('Thao tác', 'Actions'),
        enableSorting: false,
        cell: ({ row }) => (
          <Button
            size="xs"
            variant="secondary"
            onClick={() => handleOpenCompare(row.original)}
          >
            <Scale className="h-3 w-3 text-brand" strokeWidth={1.8} />
            {tr('So sánh báo giá', 'Compare Bids')}
          </Button>
        ),
        meta: { minWidth: 145, align: 'right' },
      },
    ],
    [tr],
  )

  const getCell = (
    cells: RfqComparisonLineCellDto[],
    bidId: string,
  ): RfqComparisonLineCellDto | undefined => cells.find((c) => c.bidId === bidId)

  const canAwardSelectedRfq =
    canAward &&
    (comparison?.status ?? compareRfq?.status ?? '').toUpperCase() !== 'AWARDED' &&
    (comparison?.status ?? compareRfq?.status ?? '').toUpperCase() !== 'CANCELLED'

  return (
    <div className="min-w-0 space-y-4">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Yêu cầu báo giá & So sánh (RFQ)', 'RFQs & Bid Comparison')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Mời 2–5 nhà cung cấp chào giá từ PR đã duyệt, chấm điểm tự động (70% giá + 30% giao hàng) và chuyển PO nháp.',
              'Invite 2–5 suppliers from approved PRs, compare bids side-by-side (70% price + 30% lead time), and award to Draft PO.',
            )}
          </p>
        </div>

        <PermissionGate permission="purchasing:po:write">
          <Button variant="primary" onClick={handleOpenCreate}>
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo RFQ mới', 'New RFQ')}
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
                {tr('API RFQ chưa sẵn sàng trên máy chủ.', 'RFQ API endpoint is not live yet.')}
              </strong>{' '}
              {tr(
                'Giao diện đã sẵn sàng kết nối tới /api/v1/purchasing/rfqs ngay khi backend Phase 7 được triển khai.',
                'UI is ready to connect to /api/v1/purchasing/rfqs once the Phase 7 backend is deployed.',
              )}
            </span>
          </div>
          <Button size="xs" variant="secondary" onClick={() => query.refetch()}>
            <RotateCcw className="h-3 w-3" strokeWidth={1.7} />
            {tr('Thử lại', 'Retry')}
          </Button>
        </div>
      )}

      {/* Compact KPI summary */}
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        <div className="rounded-[4px] border border-border bg-surface px-3.5 py-2.5">
          <p className="text-[11px] font-medium uppercase tracking-wide text-ink-muted">
            {tr('Tổng số RFQ', 'Total RFQs')}
          </p>
          <p className="mt-1 text-[20px] font-semibold leading-none tabular-nums text-ink">
            {endpointPending ? '—' : stats.total}
          </p>
        </div>
        <div className="rounded-[4px] border border-border bg-surface px-3.5 py-2.5">
          <p className="text-[11px] font-medium uppercase tracking-wide text-ink-muted">
            {tr('Đang mở nhận giá', 'Open for Bids')}
          </p>
          <p className="mt-1 text-[20px] font-semibold leading-none tabular-nums text-brand">
            {endpointPending ? '—' : stats.openCount}
          </p>
        </div>
        <div className="rounded-[4px] border border-border bg-surface px-3.5 py-2.5">
          <p className="text-[11px] font-medium uppercase tracking-wide text-ink-muted">
            {tr('Đã trao thầu', 'Awarded')}
          </p>
          <p className="mt-1 text-[20px] font-semibold leading-none tabular-nums text-status-success">
            {endpointPending ? '—' : stats.awardedCount}
          </p>
        </div>
      </div>

      {/* Filters */}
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
            placeholder={tr('Tìm số RFQ hoặc tiêu đề...', 'Search RFQ number or title...')}
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
          />
        </div>
        <select
          value={status}
          onChange={(e) => {
            setStatus(e.target.value)
            setPage(0)
          }}
          aria-label={tr('Lọc theo trạng thái RFQ', 'Filter by RFQ status')}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
        >
          <option value="">{tr('Tất cả trạng thái', 'All statuses')}</option>
          <option value="DRAFT">{tr('Nháp', 'Draft')}</option>
          <option value="OPEN">{tr('Đang mở', 'Open')}</option>
          <option value="AWARDED">{tr('Đã trao thầu', 'Awarded')}</option>
          <option value="CANCELLED">{tr('Đã hủy', 'Cancelled')}</option>
        </select>
        {(search || status) && (
          <Button
            size="sm"
            variant="ghost"
            onClick={() => {
              setSearch('')
              setStatus('')
              setPage(0)
            }}
          >
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            {tr('Đặt lại', 'Reset')}
          </Button>
        )}
      </div>

      {/* Main Table */}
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
        emptyTitle={tr('Chưa có yêu cầu báo giá nào.', 'No RFQs found.')}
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

      {/* Bid Comparison Matrix SlideOverDrawer */}
      <SlideOverDrawer
        open={compareRfq !== null}
        size="lg"
        title={
          compareRfq
            ? `${tr('Ma trận so sánh báo giá', 'Bid Comparison Matrix')} — ${compareRfq.rfqNo}`
            : ''
        }
        subtitle={compareRfq?.title}
        onClose={() => {
          setCompareRfq(null)
          setAddBidOpen(false)
        }}
        footer={
          <div className="flex w-full items-center justify-between gap-2">
            <span className="text-[11.5px] text-ink-muted">
              {tr('Trọng số điểm: 70% đơn giá · 30% giao hàng', 'Scoring weight: 70% price · 30% lead time')}
            </span>
            <Button variant="secondary" onClick={() => setCompareRfq(null)}>
              {tr('Đóng', 'Close')}
            </Button>
          </div>
        }
      >
        {compareRfq && (
          <div className="space-y-4">
            {/* Summary strip */}
            <div className="flex flex-wrap items-center justify-between gap-2 rounded-[4px] border border-border bg-canvas/60 px-3 py-2 text-[12px]">
              <div className="flex flex-wrap items-center gap-3">
                <RfqStatusDot status={comparison?.status ?? compareRfq.status} />
                <span className="text-ink-secondary">
                  {tr('Hạn nộp:', 'Deadline:')}{' '}
                  <strong className="font-medium tabular-nums text-ink">
                    {comparison?.deadlineDate ?? compareRfq.deadlineDate}
                  </strong>
                </span>
                {(comparison?.prNo ?? compareRfq.prNo) && (
                  <span className="text-ink-secondary">
                    PR:{' '}
                    <strong className="font-mono font-medium text-ink">
                      {comparison?.prNo ?? compareRfq.prNo}
                    </strong>
                  </span>
                )}
                {(comparison?.awardedPoNo ?? compareRfq.awardedPoNo) && (
                  <span className="inline-flex items-center gap-1 rounded-[3px] border border-status-success/30 bg-[#ecfdf5] px-1.5 py-0.5 font-mono text-[11px] font-medium text-status-success">
                    <CheckCircle2 className="h-3 w-3" strokeWidth={1.8} />
                    PO: {comparison?.awardedPoNo ?? compareRfq.awardedPoNo}
                  </span>
                )}
              </div>

              {canWrite &&
                (comparison?.status ?? compareRfq.status).toUpperCase() !== 'AWARDED' &&
                (comparison?.status ?? compareRfq.status).toUpperCase() !== 'CANCELLED' && (
                  <Button
                    size="xs"
                    variant="secondary"
                    onClick={() => {
                      setAddBidOpen((prev) => !prev)
                      setBidFormError(null)
                    }}
                  >
                    <Plus className="h-3 w-3" strokeWidth={1.8} />
                    {addBidOpen
                      ? tr('Ẩn biểu mẫu', 'Hide Bid Form')
                      : tr('Thêm báo giá NCC', 'Add Supplier Bid')}
                  </Button>
                )}
            </div>

            {comparisonEndpointPending && (
              <div className="flex items-center gap-2 rounded-[4px] border border-brand/25 bg-brand-subtle/70 px-3 py-2.5 text-[12px] text-ink-secondary">
                <Info className="h-4 w-4 shrink-0 text-brand" strokeWidth={1.7} />
                <span>
                  {tr(
                    'Endpoint so sánh báo giá chưa sẵn sàng trên máy chủ (/purchasing/rfqs/{id}/comparison).',
                    'Comparison endpoint is not yet live (/purchasing/rfqs/{id}/comparison).',
                  )}
                </span>
              </div>
            )}

            {/* Inline add supplier bid form */}
            {addBidOpen && comparisonLines.length > 0 && (
              <div className="space-y-3 rounded-[4px] border border-border-strong bg-surface p-3">
                <p className="text-[12px] font-semibold text-ink">
                  {tr('Ghi nhận báo giá nhà cung cấp', 'Submit Supplier Bid')}
                </p>
                {bidFormError && (
                  <div className="rounded-[3px] border border-status-danger/40 bg-[#fef2f2] px-2.5 py-1.5 text-[12px] text-status-danger">
                    {bidFormError}
                  </div>
                )}
                <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-3">
                  <div className="sm:col-span-2">
                    <label className="mb-1 block text-[11px] font-medium text-ink-muted">
                      {tr('Nhà cung cấp', 'Supplier')} *
                    </label>
                    <select
                      value={bidSupplierId}
                      onChange={(e) => setBidSupplierId(e.target.value)}
                      className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] focus:border-brand focus:outline-none"
                    >
                      <option value="">{tr('-- Chọn nhà cung cấp --', '-- Select supplier --')}</option>
                      {suppliers.map((s) => (
                        <option key={s.id} value={s.id}>
                          {s.code} — {s.name}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div>
                    <label className="mb-1 block text-[11px] font-medium text-ink-muted">
                      {tr('Giao hàng (ngày)', 'Lead Time (days)')} *
                    </label>
                    <input
                      type="number"
                      min={0}
                      value={bidLeadTime}
                      onChange={(e) => setBidLeadTime(e.target.value)}
                      className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                    />
                  </div>
                  <div>
                    <label className="mb-1 block text-[11px] font-medium text-ink-muted">
                      {tr('Điều khoản TT', 'Payment Terms')}
                    </label>
                    <input
                      type="text"
                      value={bidPaymentTerms}
                      onChange={(e) => setBidPaymentTerms(e.target.value)}
                      className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] focus:border-brand focus:outline-none"
                    />
                  </div>
                  <div className="sm:col-span-2">
                    <label className="mb-1 block text-[11px] font-medium text-ink-muted">
                      {tr('Ghi chú', 'Notes')}
                    </label>
                    <input
                      type="text"
                      value={bidNotes}
                      onChange={(e) => setBidNotes(e.target.value)}
                      className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] focus:border-brand focus:outline-none"
                    />
                  </div>
                </div>

                <div className="erp-scroll overflow-x-auto rounded-[3px] border border-border">
                  <table className="w-full border-collapse text-[12px]">
                    <thead className="border-b border-border bg-canvas">
                      <tr>
                        <th className="px-2.5 py-1.5 text-left text-[11px] font-semibold uppercase text-ink-secondary">
                          {tr('Sản phẩm', 'Product')}
                        </th>
                        <th className="px-2.5 py-1.5 text-right text-[11px] font-semibold uppercase text-ink-secondary">
                          {tr('SL', 'Qty')}
                        </th>
                        <th className="px-2.5 py-1.5 text-right text-[11px] font-semibold uppercase text-ink-secondary">
                          {tr('Đơn giá (VND)', 'Unit Price')}
                        </th>
                        <th className="px-2.5 py-1.5 text-right text-[11px] font-semibold uppercase text-ink-secondary">
                          {tr('VAT %', 'Tax %')}
                        </th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-border">
                      {comparisonLines.map((ln) => {
                        const val = bidPrices[ln.rfqLineId] ?? { unitPrice: '', taxRate: '10' }
                        return (
                          <tr key={ln.rfqLineId}>
                            <td className="px-2.5 py-1.5">
                              <span className="font-mono text-[11px] text-brand">{ln.sku ?? '—'}</span>
                              <span className="ml-1.5 text-ink">{ln.productName}</span>
                            </td>
                            <td className="px-2.5 py-1.5 text-right tabular-nums">{ln.qty}</td>
                            <td className="px-2.5 py-1.5 text-right">
                              <input
                                type="number"
                                min={0}
                                step="any"
                                value={val.unitPrice}
                                onChange={(e) =>
                                  setBidPrices((prev) => ({
                                    ...prev,
                                    [ln.rfqLineId]: { ...val, unitPrice: e.target.value },
                                  }))
                                }
                                className="h-[28px] w-[120px] rounded-[3px] border border-border-strong px-2 text-right tabular-nums focus:border-brand focus:outline-none"
                              />
                            </td>
                            <td className="px-2.5 py-1.5 text-right">
                              <input
                                type="number"
                                min={0}
                                max={100}
                                step="any"
                                value={val.taxRate}
                                onChange={(e) =>
                                  setBidPrices((prev) => ({
                                    ...prev,
                                    [ln.rfqLineId]: { ...val, taxRate: e.target.value },
                                  }))
                                }
                                className="h-[28px] w-[68px] rounded-[3px] border border-border-strong px-2 text-right tabular-nums focus:border-brand focus:outline-none"
                              />
                            </td>
                          </tr>
                        )
                      })}
                    </tbody>
                  </table>
                </div>

                <div className="flex justify-end gap-2">
                  <Button size="xs" variant="secondary" onClick={() => setAddBidOpen(false)}>
                    {tr('Hủy', 'Cancel')}
                  </Button>
                  <Button
                    size="xs"
                    variant="primary"
                    loading={submitBidMutation.isPending}
                    onClick={() => submitBidMutation.mutate()}
                  >
                    {tr('Lưu báo giá', 'Save Bid')}
                  </Button>
                </div>
              </div>
            )}

            {/* Legend */}
            {comparisonBids.length > 0 && (
              <div className="flex flex-wrap items-center gap-3 text-[11px] text-ink-secondary">
                <span className="inline-flex items-center gap-1.5">
                  <span className="h-2.5 w-2.5 rounded-[2px] border border-status-success/40 bg-[#ecfdf5]" />
                  {tr('Đơn giá thấp nhất', 'Lowest unit price')}
                </span>
                <span className="inline-flex items-center gap-1.5">
                  <span className="h-2.5 w-2.5 rounded-[2px] border border-brand/30 bg-brand-subtle" />
                  {tr('Thời gian giao nhanh nhất', 'Shortest lead time')}
                </span>
              </div>
            )}

            {/* Matrix Table */}
            {comparisonQuery.isLoading ? (
              <div className="space-y-2 rounded-[4px] border border-border p-4">
                {[0, 1, 2].map((i) => (
                  <div key={i} className="h-8 animate-pulse rounded-[2px] bg-surface-muted" />
                ))}
              </div>
            ) : comparisonBids.length === 0 ? (
              !comparisonEndpointPending && (
                <div className="rounded-[4px] border border-border bg-surface px-4 py-10 text-center text-[12.5px] text-ink-secondary">
                  {tr(
                    'Chưa có báo giá nhà cung cấp nào cho RFQ này.',
                    'No supplier bids submitted for this RFQ yet.',
                  )}
                </div>
              )
            ) : (
              <div className="erp-scroll overflow-x-auto rounded-[4px] border border-border bg-surface">
                <table className="w-full border-collapse text-left text-[12px]">
                  <thead className="border-b border-border bg-canvas">
                    <tr>
                      <th className="min-w-[180px] px-3 py-2.5 text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
                        {tr('Mặt hàng / Số lượng', 'Item / Qty')}
                      </th>
                      {comparisonBids.map((bid) => {
                        const isFastest =
                          bid.isShortestLeadTime ||
                          bid.id === comparison?.shortestLeadTimeBidId ||
                          (shortestLeadTime !== null && bid.leadTimeDays === shortestLeadTime)
                        const isRecommended = bid.id === comparison?.recommendedBidId
                        const isAwarded =
                          bid.status.toUpperCase() === 'AWARDED' ||
                          bid.id === comparison?.awardedBidId

                        return (
                          <th
                            key={bid.id}
                            className={cn(
                              'min-w-[170px] border-l border-border px-3 py-2.5 align-top',
                              isAwarded && 'bg-[#ecfdf5]/70',
                              !isAwarded && isRecommended && 'bg-brand-subtle/60',
                            )}
                          >
                            <div className="flex flex-col gap-1">
                              <div className="flex items-center justify-between gap-1">
                                <span className="truncate font-semibold text-ink">
                                  {bid.supplierName ?? bid.supplierCode ?? 'Supplier'}
                                </span>
                                {isAwarded && (
                                  <span className="shrink-0 rounded-[2px] border border-status-success/40 bg-[#ecfdf5] px-1 py-0.5 text-[9.5px] font-semibold uppercase text-status-success">
                                    {tr('Thắng thầu', 'Awarded')}
                                  </span>
                                )}
                                {!isAwarded && isRecommended && (
                                  <span className="shrink-0 rounded-[2px] border border-brand/30 bg-brand-subtle px-1 py-0.5 text-[9.5px] font-semibold uppercase text-brand">
                                    {tr('Đề xuất', 'Top')}
                                  </span>
                                )}
                              </div>
                              <div className="flex flex-wrap items-center gap-2 text-[11px] font-normal text-ink-secondary">
                                <span
                                  className={cn(
                                    'inline-flex items-center gap-1 rounded-[2px] px-1 py-0.5 tabular-nums',
                                    isFastest
                                      ? 'border border-brand/30 bg-brand-subtle font-medium text-brand'
                                      : 'text-ink-secondary',
                                  )}
                                >
                                  <Clock className="h-3 w-3" strokeWidth={1.7} />
                                  {bid.leadTimeDays} {tr('ngày', 'd')}
                                </span>
                                {bid.paymentTerms && (
                                  <span className="truncate">{bid.paymentTerms}</span>
                                )}
                              </div>
                              {bid.score !== undefined && bid.score !== null && (
                                <span className="text-[10.5px] font-normal tabular-nums text-ink-muted">
                                  {tr('Điểm:', 'Score:')}{' '}
                                  <strong className="font-semibold text-ink">
                                    {Number(bid.score).toFixed(1)}
                                  </strong>
                                </span>
                              )}
                            </div>
                          </th>
                        )
                      })}
                    </tr>
                  </thead>

                  <tbody className="divide-y divide-border">
                    {comparisonLines.map((ln) => {
                      const rowPrices = comparisonBids
                        .map((b) => toNum(getCell(ln.cells, b.id)?.unitPrice))
                        .filter(Number.isFinite)
                      const minUnitPrice =
                        ln.lowestUnitPrice !== undefined
                          ? toNum(ln.lowestUnitPrice)
                          : rowPrices.length > 0
                            ? Math.min(...rowPrices)
                            : NaN

                      return (
                        <tr key={ln.rfqLineId}>
                          <td className="px-3 py-2 align-top">
                            <p className="font-mono text-[11px] font-medium text-brand">
                              {ln.sku ?? '—'}
                            </p>
                            <p className="text-[12px] text-ink">{ln.productName}</p>
                            <p className="text-[11px] tabular-nums text-ink-muted">
                              {tr('SL:', 'Qty:')} {ln.qty} {ln.uomCode ?? ''}
                            </p>
                          </td>
                          {comparisonBids.map((bid) => {
                            const cell = getCell(ln.cells, bid.id)
                            const price = toNum(cell?.unitPrice)
                            const isLowest =
                              cell?.isLowestUnitPrice ||
                              (Number.isFinite(price) &&
                                Number.isFinite(minUnitPrice) &&
                                price === minUnitPrice)

                            return (
                              <td
                                key={bid.id}
                                className={cn(
                                  'border-l border-border px-3 py-2 text-right align-top tabular-nums',
                                  isLowest && 'bg-[#ecfdf5]/75',
                                )}
                              >
                                {cell ? (
                                  <div className="space-y-0.5">
                                    <div
                                      className={cn(
                                        'text-[12.5px]',
                                        isLowest ? 'font-semibold text-status-success' : 'text-ink',
                                      )}
                                    >
                                      <CurrencyText
                                        value={cell.unitPrice}
                                        className={isLowest ? 'text-status-success' : undefined}
                                      />
                                    </div>
                                    <div className="text-[10.5px] text-ink-muted">
                                      VAT {cell.taxRate}%
                                      {isLowest && (
                                        <span className="ml-1.5 font-medium text-status-success">
                                          · {tr('Rẻ nhất', 'Best')}
                                        </span>
                                      )}
                                    </div>
                                  </div>
                                ) : (
                                  <span className="text-ink-muted">—</span>
                                )}
                              </td>
                            )
                          })}
                        </tr>
                      )
                    })}

                    {/* Total row */}
                    <tr className="border-t border-border-strong bg-canvas/50 font-semibold">
                      <td className="px-3 py-2.5 text-[12px] text-ink">
                        {tr('Tổng giá trị báo giá', 'Total Bid Amount')}
                      </td>
                      {comparisonBids.map((bid) => {
                        const total = toNum(bid.totalAmount)
                        const isLowestTotal =
                          bid.isLowestTotal ||
                          bid.id === comparison?.lowestBidId ||
                          (lowestTotalAmount !== null && total === lowestTotalAmount)
                        return (
                          <td
                            key={bid.id}
                            className={cn(
                              'border-l border-border px-3 py-2.5 text-right tabular-nums',
                              isLowestTotal && 'bg-[#ecfdf5]/60',
                            )}
                          >
                            <CurrencyText
                              value={bid.totalAmount}
                              className={isLowestTotal ? 'text-status-success' : undefined}
                            />
                          </td>
                        )
                      })}
                    </tr>

                    {/* Award action row */}
                    {canAwardSelectedRfq && (
                      <tr className="bg-surface">
                        <td className="px-3 py-2.5 text-[11.5px] text-ink-muted">
                          {tr('Chọn nhà cung cấp trúng thầu', 'Select winning supplier')}
                        </td>
                        {comparisonBids.map((bid) => (
                          <td key={bid.id} className="border-l border-border px-3 py-2.5 text-right">
                            <Button
                              size="xs"
                              variant={
                                bid.id === comparison?.recommendedBidId ? 'primary' : 'secondary'
                              }
                              onClick={() => {
                                setAwardBid(bid)
                                if (!awardWarehouseId && warehouses[0]?.id) {
                                  setAwardWarehouseId(warehouses[0].id)
                                }
                              }}
                            >
                              <Award className="h-3 w-3" strokeWidth={1.8} />
                              {tr('Trao thầu & Tạo PO', 'Award & PO')}
                            </Button>
                          </td>
                        ))}
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        )}
      </SlideOverDrawer>

      {/* Create RFQ SlideOverDrawer */}
      <SlideOverDrawer
        open={createOpen}
        size="lg"
        title={tr('Tạo yêu cầu báo giá (RFQ)', 'Create Request for Quotation')}
        subtitle={tr(
          'Có thể kế thừa danh sách hàng từ một PR đã được duyệt.',
          'Optionally seed line items from an approved Purchase Requisition.',
        )}
        onClose={() => {
          if (!createMutation.isPending) setCreateOpen(false)
        }}
        footer={
          <>
            <Button
              variant="secondary"
              disabled={createMutation.isPending}
              onClick={() => setCreateOpen(false)}
            >
              {tr('Hủy', 'Cancel')}
            </Button>
            <Button
              variant="primary"
              loading={createMutation.isPending}
              onClick={handleSubmitCreate}
            >
              {tr('Tạo RFQ', 'Create RFQ')}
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
                {tr('Kế thừa từ PR đã duyệt (Tùy chọn)', 'Seed from Approved PR (Optional)')}
              </label>
              <select
                value={prId}
                onChange={(e) => handleSelectPr(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
              >
                <option value="">{tr('— Tạo RFQ độc lập —', '— Standalone RFQ —')}</option>
                {approvedPrs.map((pr) => (
                  <option key={pr.id} value={pr.id}>
                    {pr.prNo} — {pr.requesterName} ({pr.branchCode})
                  </option>
                ))}
              </select>
            </div>

            <div className="sm:col-span-2">
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Tiêu đề RFQ', 'RFQ Title')} <span className="text-status-danger">*</span>
              </label>
              <input
                type="text"
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                placeholder={tr(
                  'VD: Báo giá laptop doanh nghiệp Q4',
                  'e.g., Q4 Enterprise Laptop Procurement',
                )}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
              />
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Hạn nộp báo giá', 'Deadline Date')} <span className="text-status-danger">*</span>
              </label>
              <input
                type="date"
                value={deadlineDate}
                onChange={(e) => setDeadlineDate(e.target.value)}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] tabular-nums focus:border-brand focus:outline-none"
              />
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
                {tr('Ghi chú', 'Notes')}
              </label>
              <input
                type="text"
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder={tr('Điều kiện giao nhận, bảo hành...', 'Delivery terms, warranty...')}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
              />
            </div>
          </div>

          <div className="space-y-2 border-t border-border pt-3">
            <div className="flex items-center justify-between">
              <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
                {tr(`Danh sách mặt hàng (${lines.length})`, `RFQ Lines (${lines.length})`)}
              </span>
              <Button
                size="xs"
                variant="secondary"
                onClick={() => setLines((prev) => [...prev, emptyRfqLine()])}
              >
                <Plus className="h-3 w-3" strokeWidth={1.8} />
                {tr('Thêm dòng', 'Add Line')}
              </Button>
            </div>

            <div className="space-y-2">
              {lines.map((ln, idx) => (
                <div
                  key={ln.key}
                  className="grid grid-cols-1 gap-2 rounded-[4px] border border-border bg-canvas/40 p-2.5 sm:grid-cols-12"
                >
                  <div className="flex items-center gap-2 sm:col-span-6">
                    <select
                      value={ln.productId}
                      onChange={(e) => {
                        const prod = products.find((p) => p.id === e.target.value)
                        setLines((prev) =>
                          prev.map((item) =>
                            item.key === ln.key
                              ? { ...item, productId: e.target.value, uomCode: prod?.uomCode ?? '' }
                              : item,
                          ),
                        )
                      }}
                      className="h-[32px] min-w-0 flex-1 rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] focus:border-brand focus:outline-none"
                    >
                      <option value="">{tr('Chọn sản phẩm...', 'Select product...')}</option>
                      {products.map((p) => (
                        <option key={p.id} value={p.id}>
                          {p.sku} — {p.name}
                        </option>
                      ))}
                    </select>
                  </div>

                  <div className="sm:col-span-2">
                    <input
                      type="number"
                      min={0.0001}
                      step="any"
                      value={ln.qty}
                      aria-label={tr(`Số lượng dòng ${idx + 1}`, `Line ${idx + 1} quantity`)}
                      onChange={(e) =>
                        setLines((prev) =>
                          prev.map((item) =>
                            item.key === ln.key ? { ...item, qty: e.target.value } : item,
                          ),
                        )
                      }
                      className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-right text-[12px] tabular-nums focus:border-brand focus:outline-none"
                    />
                  </div>

                  <div className="sm:col-span-3">
                    <input
                      type="text"
                      value={ln.notes}
                      placeholder={tr('Ghi chú...', 'Notes...')}
                      onChange={(e) =>
                        setLines((prev) =>
                          prev.map((item) =>
                            item.key === ln.key ? { ...item, notes: e.target.value } : item,
                          ),
                        )
                      }
                      className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] focus:border-brand focus:outline-none"
                    />
                  </div>

                  <div className="flex items-center justify-end sm:col-span-1">
                    <button
                      type="button"
                      disabled={lines.length <= 1}
                      onClick={() => setLines((prev) => prev.filter((item) => item.key !== ln.key))}
                      aria-label={tr('Xóa dòng', 'Remove line')}
                      className="rounded-[2px] p-1 text-ink-muted hover:bg-surface-muted hover:text-status-danger disabled:opacity-30"
                    >
                      <Trash2 className="h-3.5 w-3.5" strokeWidth={1.6} />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      </SlideOverDrawer>

      {/* Award & Convert to PO Confirmation */}
      <ConfirmActionDialog
        open={awardBid !== null}
        title={tr('Trao thầu & Chuyển thành Đơn mua (PO)?', 'Award Bid & Convert to Draft PO?')}
        impactSummary={
          awardBid && (
            <div className="space-y-2.5 text-[12.5px]">
              <p>
                {tr('Bạn chuẩn bị trao thầu RFQ', 'You are awarding RFQ')}{' '}
                <strong className="font-mono">{compareRfq?.rfqNo}</strong>{' '}
                {tr('cho nhà cung cấp', 'to supplier')}{' '}
                <strong>{awardBid.supplierName ?? awardBid.supplierCode}</strong>.
              </p>
              <div className="grid grid-cols-2 gap-2 rounded-[3px] border border-border bg-surface p-2.5 text-[12px]">
                <div>
                  <span className="text-ink-muted">{tr('Tổng báo giá', 'Bid Total')}</span>
                  <div className="font-semibold">
                    <CurrencyText value={awardBid.totalAmount} />
                  </div>
                </div>
                <div>
                  <span className="text-ink-muted">{tr('Thời gian giao', 'Lead Time')}</span>
                  <div className="font-semibold tabular-nums">
                    {awardBid.leadTimeDays} {tr('ngày', 'days')}
                  </div>
                </div>
              </div>
              <div className="space-y-1">
                <label
                  htmlFor="award-warehouse-select"
                  className="block text-[11.5px] font-medium text-ink"
                >
                  {tr('Kho nhận hàng cho PO nháp', 'Receiving Warehouse for Draft PO')}{' '}
                  <span className="text-status-danger">*</span>
                </label>
                <select
                  id="award-warehouse-select"
                  value={awardWarehouseId}
                  onChange={(e) => setAwardWarehouseId(e.target.value)}
                  className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface px-2 text-[12px] focus:border-brand focus:outline-none"
                >
                  <option value="">{tr('-- Chọn kho nhận hàng --', '-- Select warehouse --')}</option>
                  {warehouses.map((w) => (
                    <option key={w.id} value={w.id}>
                      {w.code} — {w.name}
                    </option>
                  ))}
                </select>
              </div>
              <p className="text-[11.5px] text-ink-secondary">
                {tr(
                  'Hệ thống sẽ tự động đánh dấu báo giá trúng thầu và khởi tạo 1 Đơn mua hàng (PO) ở trạng thái Nháp.',
                  'This atomically marks the winning bid as AWARDED and generates a Draft Purchase Order.',
                )}
              </p>
            </div>
          )
        }
        confirmLabel={tr('Trao thầu & Tạo PO', 'Award & Create PO')}
        loading={awardMutation.isPending}
        onCancel={() => setAwardBid(null)}
        onConfirm={() => {
          awardMutation.mutate()
        }}
      />
    </div>
  )
}
