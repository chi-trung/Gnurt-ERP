import { Fragment, useEffect, useMemo, useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { useNavigate, useSearchParams } from 'react-router-dom'
import {
  ArrowRight,
  ExternalLink,
  GitBranch,
  Info,
  RotateCcw,
  Search,
} from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import {
  isEndpointUnavailable,
  phase7GovApi,
  type TraceabilityEntityType,
  type TraceabilityNodeDto,
} from '@/api/phase7GovApi'
import { CurrencyText, DataTable, StatusIndicator } from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { cn } from '@/lib/utils'

interface StageDef {
  stageNo: string
  vi: string
  en: string
  types: string[]
}

const ENTITY_OPTIONS: Array<{ id: TraceabilityEntityType; vi: string; en: string; chain: 'P2P' | 'O2C' }> = [
  { id: 'PR', vi: 'Đề nghị mua (PR)', en: 'Purchase Req (PR)', chain: 'P2P' },
  { id: 'PO', vi: 'Đơn mua hàng (PO)', en: 'Purchase Order (PO)', chain: 'P2P' },
  { id: 'GRN', vi: 'Phiếu nhập kho (GRN)', en: 'Goods Receipt (GRN)', chain: 'P2P' },
  { id: 'BILL', vi: 'Hóa đơn NCC (BILL)', en: 'Supplier Bill (BILL)', chain: 'P2P' },
  { id: 'QT', vi: 'Báo giá (QT)', en: 'Quotation (QT)', chain: 'O2C' },
  { id: 'SO', vi: 'Đơn bán hàng (SO)', en: 'Sales Order (SO)', chain: 'O2C' },
  { id: 'DO', vi: 'Phiếu xuất kho (DO)', en: 'Delivery Order (DO)', chain: 'O2C' },
  { id: 'INVOICE', vi: 'Hóa đơn bán (INVOICE)', en: 'Sales Invoice (INVOICE)', chain: 'O2C' },
  { id: 'RETURN', vi: 'Trả hàng (RETURN)', en: 'Sales Return (RETURN)', chain: 'O2C' },
]

const P2P_STAGES: StageDef[] = [
  { stageNo: '01', vi: 'Đề nghị mua', en: 'Requisition', types: ['PR'] },
  { stageNo: '02', vi: 'Đơn mua hàng', en: 'Purchase Order', types: ['PO'] },
  { stageNo: '03', vi: 'Nhập kho', en: 'Goods Receipt', types: ['GRN'] },
  { stageNo: '04', vi: 'Hóa đơn NCC', en: 'Supplier Bill', types: ['BILL', 'SUPPLIER_BILL'] },
  { stageNo: '05', vi: 'Thanh toán AP', en: 'AP Payment', types: ['PAYMENT', 'AP_PAYMENT'] },
  { stageNo: '06', vi: 'Bút toán sổ cái', en: 'Journal Entry', types: ['JE', 'JOURNAL_ENTRY', 'JOURNAL'] },
]

const O2C_STAGES: StageDef[] = [
  { stageNo: '01', vi: 'Báo giá', en: 'Quotation', types: ['QT', 'QUOTATION'] },
  { stageNo: '02', vi: 'Đơn bán hàng', en: 'Sales Order', types: ['SO', 'SALES_ORDER'] },
  { stageNo: '03', vi: 'Xuất giao hàng', en: 'Delivery Order', types: ['DO', 'DELIVERY_ORDER'] },
  { stageNo: '04', vi: 'Hóa đơn bán', en: 'Sales Invoice', types: ['INVOICE', 'SALES_INVOICE'] },
  { stageNo: '05', vi: 'Thu tiền / Trả hàng', en: 'Receipt / Return', types: ['RECEIPT', 'AR_RECEIPT', 'PAYMENT', 'RETURN', 'SALES_RETURN'] },
  { stageNo: '06', vi: 'Bút toán sổ cái', en: 'Journal Entry', types: ['JE', 'JOURNAL_ENTRY', 'JOURNAL'] },
]

function isValidEntityType(value: string | null): value is TraceabilityEntityType {
  return ENTITY_OPTIONS.some((opt) => opt.id === value)
}

interface EdgeTableRow {
  id: string
  fromDocNo: string
  fromType: string
  relation: string
  toDocNo: string
  toType: string
}

export function TraceabilityPage() {
  const tr = useTr()
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()

  const initialType = isValidEntityType(searchParams.get('entityType'))
    ? (searchParams.get('entityType') as TraceabilityEntityType)
    : 'PO'
  const initialId = searchParams.get('entityId') ?? ''

  const [entityType, setEntityType] = useState<TraceabilityEntityType>(initialType)
  const [entityIdInput, setEntityIdInput] = useState(initialId)
  const [submitted, setSubmitted] = useState<{
    entityType: TraceabilityEntityType
    entityId: string
  } | null>(initialId ? { entityType: initialType, entityId: initialId } : null)

  useEffect(() => {
    const paramType = searchParams.get('entityType')
    const paramId = searchParams.get('entityId')
    if (isValidEntityType(paramType) && paramId) {
      setEntityType(paramType)
      setEntityIdInput(paramId)
      setSubmitted({ entityType: paramType, entityId: paramId })
    }
  }, [searchParams])

  const graphQuery = useQuery({
    queryKey: ['reporting', 'traceability', submitted?.entityType, submitted?.entityId],
    queryFn: () => {
      if (!submitted) {
        return Promise.reject(new Error('Missing document identifier'))
      }
      return phase7GovApi.getTraceabilityGraph({
        entityType: submitted.entityType,
        entityId: submitted.entityId,
      })
    },
    enabled: Boolean(submitted?.entityId),
    retry: false,
  })

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    const trimmed = entityIdInput.trim()
    if (!trimmed) return
    setSubmitted({ entityType, entityId: trimmed })
    setSearchParams({ entityType, entityId: trimmed })
  }

  const handlePivotTrace = (node: TraceabilityNodeDto) => {
    const normalized = node.entityType.toUpperCase()
    if (!isValidEntityType(normalized)) return
    setEntityType(normalized)
    setEntityIdInput(node.id)
    setSubmitted({ entityType: normalized, entityId: node.id })
    setSearchParams({ entityType: normalized, entityId: node.id })
  }

  const graph = graphQuery.data ?? null

  const activeChain: 'P2P' | 'O2C' = useMemo(() => {
    const currentType = (graph?.rootType ?? submitted?.entityType ?? entityType).toUpperCase()
    const found = ENTITY_OPTIONS.find((opt) => opt.id === currentType)
    return found?.chain ?? 'P2P'
  }, [graph?.rootType, submitted?.entityType, entityType])

  const stageColumns = useMemo(() => {
    const template = activeChain === 'P2P' ? P2P_STAGES : O2C_STAGES
    const nodes = graph?.nodes ?? []
    const usedIds = new Set<string>()

    const mapped = template.map((stage) => {
      const matchedNodes = nodes.filter((n) =>
        stage.types.includes(n.entityType.toUpperCase()),
      )
      matchedNodes.forEach((n) => usedIds.add(n.id))
      return { ...stage, nodes: matchedNodes }
    })

    const extraNodes = nodes.filter((n) => !usedIds.has(n.id))
    if (extraNodes.length > 0) {
      mapped[mapped.length - 1] = {
        ...mapped[mapped.length - 1],
        nodes: [...mapped[mapped.length - 1].nodes, ...extraNodes],
      }
    }

    return mapped
  }, [activeChain, graph?.nodes])

  const edgeRows = useMemo<EdgeTableRow[]>(() => {
    if (!graph) return []
    const byId = new Map<string, TraceabilityNodeDto>()
    for (const node of graph.nodes) byId.set(node.id, node)
    return graph.edges.map((edge, idx) => {
      const from = byId.get(edge.fromId)
      const to = byId.get(edge.toId)
      return {
        id: `${edge.fromId}-${edge.toId}-${idx}`,
        fromDocNo: from?.docNo ?? edge.fromId.slice(0, 8),
        fromType: from?.entityType ?? '—',
        relation: edge.relation,
        toDocNo: to?.docNo ?? edge.toId.slice(0, 8),
        toType: to?.entityType ?? '—',
      }
    })
  }, [graph])

  const edgeColumns = useMemo<ColumnDef<EdgeTableRow>[]>(
    () => [
      {
        id: 'from',
        header: () => tr('Chứng từ nguồn', 'Source Document'),
        meta: { minWidth: 165 },
        cell: ({ row }) => (
          <div className="flex items-center gap-2">
            <span className="rounded-[2px] border border-border bg-canvas px-1.5 py-0.5 font-mono text-[10px] font-medium text-ink-secondary">
              {row.original.fromType}
            </span>
            <span className="font-mono text-[12px] font-semibold text-brand">
              {row.original.fromDocNo}
            </span>
          </div>
        ),
      },
      {
        accessorKey: 'relation',
        header: () => tr('Quan hệ liên kết', 'Relation'),
        meta: { minWidth: 140 },
        cell: ({ row }) => (
          <span className="inline-flex items-center gap-1 font-mono text-[11px] font-medium text-ink-secondary">
            <ArrowRight className="h-3 w-3 text-ink-muted" strokeWidth={1.8} />
            {row.original.relation.replace(/_/g, ' ')}
          </span>
        ),
      },
      {
        id: 'to',
        header: () => tr('Chứng từ đích', 'Target Document'),
        meta: { minWidth: 165 },
        cell: ({ row }) => (
          <div className="flex items-center gap-2">
            <span className="rounded-[2px] border border-border bg-canvas px-1.5 py-0.5 font-mono text-[10px] font-medium text-ink-secondary">
              {row.original.toType}
            </span>
            <span className="font-mono text-[12px] font-semibold text-brand">
              {row.original.toDocNo}
            </span>
          </div>
        ),
      },
    ],
    [tr],
  )

  const parsedError = graphQuery.error ? extractApiErrorMessage(graphQuery.error) : null
  const errorUnavailable = graphQuery.error ? isEndpointUnavailable(graphQuery.error) : false

  return (
    <div className="min-w-0 space-y-4">
      {/* Header */}
      <div className="border-b border-border pb-3">
        <h1 className="text-[20px] font-semibold tracking-tight text-ink">
          {tr('Truy vết chứng từ xuyên suốt', 'Document Traceability Graph')}
        </h1>
        <p className="mt-0.5 text-[13px] text-ink-secondary">
          {tr(
            'Theo dõi toàn bộ phả hệ chứng từ thượng nguồn và hạ nguồn trong chu trình Mua-đến-Trả (P2P) và Bán-đến-Thu (O2C).',
            'Inspect full upstream and downstream document lineage across Procure-to-Pay (P2P) and Order-to-Cash (O2C).',
          )}
        </p>
      </div>

      {/* Search / Entity Selector Toolbar */}
      <form
        onSubmit={handleSubmit}
        className="space-y-2.5 rounded-[4px] border border-border bg-surface p-3.5"
      >
        <div className="flex flex-wrap items-end gap-2.5">
          <div className="w-full space-y-1 sm:w-[220px]">
            <label htmlFor="trace-type" className="block text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              {tr('Loại chứng từ', 'Entity Type')}
            </label>
            <select
              id="trace-type"
              value={entityType}
              onChange={(e) => setEntityType(e.target.value as TraceabilityEntityType)}
              className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
            >
              <optgroup label="P2P — Procure to Pay">
                {ENTITY_OPTIONS.filter((o) => o.chain === 'P2P').map((opt) => (
                  <option key={opt.id} value={opt.id}>
                    {tr(opt.vi, opt.en)}
                  </option>
                ))}
              </optgroup>
              <optgroup label="O2C — Order to Cash">
                {ENTITY_OPTIONS.filter((o) => o.chain === 'O2C').map((opt) => (
                  <option key={opt.id} value={opt.id}>
                    {tr(opt.vi, opt.en)}
                  </option>
                ))}
              </optgroup>
            </select>
          </div>

          <div className="min-w-0 flex-1 space-y-1">
            <label htmlFor="trace-id" className="block text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              {tr('UUID chứng từ / Mã tra cứu', 'Document UUID / Identifier')}
            </label>
            <div className="relative">
              <Search
                className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted"
                strokeWidth={1.7}
              />
              <input
                id="trace-id"
                type="text"
                value={entityIdInput}
                onChange={(e) => setEntityIdInput(e.target.value)}
                placeholder={tr(
                  'Dán UUID chứng từ (ví dụ: 550e8400-e29b-41d4-a716-446655440000)...',
                  'Paste document UUID (e.g., 550e8400-e29b-41d4-a716-446655440000)...',
                )}
                className="h-[34px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-3 font-mono text-[12px] text-ink placeholder:font-sans placeholder:text-ink-muted focus:border-brand focus:outline-none"
              />
            </div>
          </div>

          <Button
            variant="primary"
            size="md"
            type="submit"
            disabled={!entityIdInput.trim()}
            loading={graphQuery.isFetching}
          >
            <GitBranch className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Truy vết', 'Trace')}
          </Button>
        </div>

        <div className="flex flex-wrap items-center gap-x-4 gap-y-1 border-t border-border pt-2 text-[11px] text-ink-muted">
          <span>
            <strong className="font-semibold text-ink-secondary">P2P:</strong>{' '}
            PR → PO → GRN → BILL → AP Payment → JE
          </span>
          <span>
            <strong className="font-semibold text-ink-secondary">O2C:</strong>{' '}
            QT → SO → DO → INVOICE → AR Receipt / Return → JE
          </span>
        </div>
      </form>

      {/* Calm Sapphire Notice when API is not yet live */}
      {parsedError && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-[4px] border border-[#c8dcf3] bg-[#f4f8fd] px-3.5 py-2.5 text-[12px] text-ink-secondary">
          <div className="flex min-w-0 items-center gap-2">
            <Info className="h-4 w-4 shrink-0 text-[#1d4e89]" strokeWidth={1.7} />
            <span className="min-w-0">
              <strong className="font-medium text-ink">
                {errorUnavailable
                  ? tr(
                      'Dịch vụ truy vết chứng từ chưa khả dụng.',
                      'Traceability graph API is not yet available on this environment.',
                    )
                  : parsedError.message}
              </strong>
              {errorUnavailable && (
                <span className="ml-1.5 text-ink-secondary">
                  {tr(
                    'Endpoint /api/v1/reporting/traceability chưa phản hồi (404 / Offline). Vui lòng thử lại sau.',
                    'Endpoint /api/v1/reporting/traceability is unreachable (404 / Offline). Retry once the backend slice is deployed.',
                  )}
                </span>
              )}
            </span>
          </div>
          <Button size="xs" variant="secondary" onClick={() => graphQuery.refetch()}>
            <RotateCcw className="h-3 w-3" strokeWidth={1.7} />
            {tr('Thử lại', 'Retry')}
          </Button>
        </div>
      )}

      {/* Interactive Horizontal Lineage Graph */}
      <section className="min-w-0 overflow-hidden rounded-[4px] border border-border bg-surface">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-border bg-canvas px-3.5 py-2">
          <div className="flex items-center gap-2">
            <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              {tr('Sơ đồ phả hệ chứng từ (01 → 06)', 'Lineage Graph (01 → 06)')}
            </span>
            {graph && (
              <span className="rounded-[2px] border border-border-strong bg-surface px-1.5 py-0.5 font-mono text-[10px] font-semibold text-brand">
                {activeChain}
              </span>
            )}
          </div>
          {graph && (
            <span className="text-[11px] tabular-nums text-ink-muted">
              {graph.nodes.length} {tr('chứng từ', 'nodes')} · {graph.edges.length}{' '}
              {tr('liên kết', 'edges')}
            </span>
          )}
        </div>

        {!submitted ? (
          <div className="px-4 py-14 text-center">
            <GitBranch
              className="mx-auto mb-2.5 h-7 w-7 text-ink-muted/60"
              strokeWidth={1.5}
            />
            <p className="text-[13px] font-medium text-ink">
              {tr('Chưa chọn chứng từ để truy vết', 'No document selected for tracing')}
            </p>
            <p className="mt-1 text-[12px] text-ink-muted">
              {tr(
                'Chọn loại chứng từ và nhập UUID ở thanh trên để hiển thị chuỗi liên kết 01 → 06.',
                'Choose an entity type and enter a document UUID above to visualize the 01 → 06 lineage.',
              )}
            </p>
          </div>
        ) : graphQuery.isLoading ? (
          <div className="grid grid-cols-2 gap-3 p-4 sm:grid-cols-3 lg:grid-cols-6">
            {Array.from({ length: 6 }).map((_, idx) => (
              <div
                key={idx}
                className="h-[112px] animate-pulse rounded-[4px] border border-border bg-surface-muted/70"
              />
            ))}
          </div>
        ) : graph && graph.nodes.length === 0 ? (
          <div className="px-4 py-12 text-center text-[12.5px] text-ink-secondary">
            {tr(
              'Không tìm thấy chuỗi liên kết cho chứng từ đã nhập.',
              'No linked documents found for the requested identifier.',
            )}
          </div>
        ) : graph ? (
          <div className="erp-scroll w-full overflow-x-auto p-4">
            <div className="flex min-w-max items-stretch gap-2">
              {stageColumns.map((stage, stageIdx) => (
                <Fragment key={stage.stageNo}>
                  {stageIdx > 0 && (
                    <div className="flex shrink-0 items-center justify-center px-0.5 pt-8">
                      <ArrowRight
                        className={cn(
                          'h-4 w-4',
                          stage.nodes.length > 0
                            ? 'text-brand/70'
                            : 'text-border-strong',
                        )}
                        strokeWidth={1.8}
                      />
                    </div>
                  )}

                  <div className="flex w-[206px] shrink-0 flex-col gap-2">
                    {/* Stage Header */}
                    <div className="flex items-center justify-between gap-2 border-b border-border pb-1.5">
                      <span className="truncate text-[11px] font-semibold text-ink-secondary">
                        {tr(stage.vi, stage.en)}
                      </span>
                      <span className="shrink-0 rounded-[2px] border border-border bg-canvas px-1.5 py-0.5 font-mono text-[10px] font-semibold tabular-nums text-ink-muted">
                        {stage.stageNo}
                      </span>
                    </div>

                    {/* Stage Nodes */}
                    {stage.nodes.length === 0 ? (
                      <div className="flex min-h-[86px] items-center justify-center rounded-[4px] border border-dashed border-border bg-canvas/35 px-3 text-[11px] text-ink-muted">
                        {tr('Chưa phát sinh', 'No record')}
                      </div>
                    ) : (
                      stage.nodes.map((node) => {
                        const isRoot =
                          node.id === graph.rootId &&
                          node.entityType.toUpperCase() === graph.rootType.toUpperCase()
                        const canPivot =
                          !isRoot && isValidEntityType(node.entityType.toUpperCase())
                        const route = node.route

                        return (
                          <div
                            key={`${node.entityType}-${node.id}`}
                            role={route ? 'button' : undefined}
                            tabIndex={route ? 0 : undefined}
                            onClick={() => {
                              if (route) navigate(route)
                            }}
                            onKeyDown={(e) => {
                              if (route && (e.key === 'Enter' || e.key === ' ')) {
                                e.preventDefault()
                                navigate(route)
                              }
                            }}
                            className={cn(
                              'group flex min-w-0 flex-col gap-1.5 rounded-[4px] border bg-surface p-2.5 text-left transition-colors',
                              isRoot
                                ? 'border-brand bg-brand-subtle/40 ring-1 ring-brand/25'
                                : 'border-border hover:border-brand/60 hover:bg-canvas/40',
                              route && 'cursor-pointer',
                            )}
                          >
                            <div className="flex items-center justify-between gap-1.5">
                              <span className="rounded-[2px] border border-border bg-surface px-1.5 py-0.5 font-mono text-[10px] font-semibold uppercase text-ink-secondary">
                                {node.entityType}
                              </span>
                              <div className="flex items-center gap-1">
                                {isRoot && (
                                  <span className="rounded-[2px] bg-brand px-1.5 py-0.5 text-[9.5px] font-semibold uppercase tracking-wide text-white">
                                    {tr('Gốc', 'Root')}
                                  </span>
                                )}
                                {route && (
                                  <ExternalLink
                                    className="h-3 w-3 text-ink-muted opacity-60 group-hover:text-brand group-hover:opacity-100"
                                    strokeWidth={1.7}
                                  />
                                )}
                              </div>
                            </div>

                            <div
                              className="truncate font-mono text-[12.5px] font-semibold text-brand"
                              title={node.docNo}
                            >
                              {node.docNo}
                            </div>

                            <div className="flex items-center justify-between gap-2 text-[11px] text-ink-muted tabular-nums">
                              <span>
                                {node.date
                                  ? dayjs(node.date).isValid()
                                    ? dayjs(node.date).format('DD/MM/YYYY')
                                    : node.date
                                  : '—'}
                              </span>
                            </div>

                            <div className="flex items-center justify-between gap-2 border-t border-border/70 pt-1.5">
                              <StatusIndicator status={node.status} className="text-[11px]" />
                              {node.amount !== null && node.amount !== undefined && (
                                <CurrencyText
                                  value={node.amount}
                                  showSymbol={false}
                                  className="text-[11.5px] font-semibold"
                                />
                              )}
                            </div>

                            {canPivot && (
                              <button
                                type="button"
                                onClick={(e) => {
                                  e.stopPropagation()
                                  handlePivotTrace(node)
                                }}
                                className="mt-0.5 inline-flex items-center gap-1 self-start text-[10.5px] font-medium text-ink-secondary hover:text-brand"
                              >
                                <GitBranch className="h-2.5 w-2.5" strokeWidth={1.8} />
                                {tr('Truy vết từ đây', 'Trace from here')}
                              </button>
                            )}
                          </div>
                        )
                      })
                    )}
                  </div>
                </Fragment>
              ))}
            </div>
          </div>
        ) : (
          <div className="px-4 py-12 text-center text-[12.5px] text-ink-muted">
            {tr(
              'Không thể tải sơ đồ phả hệ. Vui lòng kiểm tra kết nối hoặc thử lại.',
              'Unable to load lineage graph. Verify the identifier and try again.',
            )}
          </div>
        )}
      </section>

      {/* Edge Relations Table */}
      {edgeRows.length > 0 && (
        <div className="space-y-2">
          <h2 className="text-[13px] font-semibold text-ink">
            {tr('Chi tiết liên kết chứng từ', 'Document Link Relations')}
          </h2>
          <DataTable
            data={edgeRows}
            columns={edgeColumns}
            emptyTitle={tr('Không có liên kết nào.', 'No edges recorded.')}
          />
        </div>
      )}
    </div>
  )
}
