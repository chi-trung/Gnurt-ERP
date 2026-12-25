import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import {
  FilePlus2,
  Info,
  Radar,
  RotateCcw,
  Search,
  XCircle,
} from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi } from '@/api/masterdataApi'
import {
  isEndpointUnavailable,
  phase7OpsApi,
  type ReorderSuggestionDto,
} from '@/api/phase7OpsApi'
import {
  BulkActionBar,
  ConfirmActionDialog,
  DataTable,
  PermissionGate,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { toast } from '@/stores/toastStore'

function ReorderStatusDot({ status }: { status: string }) {
  const tr = useTr()
  const norm = status.toUpperCase()
  const meta =
    norm === 'CONVERTED'
      ? { label: tr('Đã tạo PR', 'Converted'), dotClass: 'bg-status-success' }
      : norm === 'DISMISSED'
        ? { label: tr('Đã bỏ qua', 'Dismissed'), dotClass: 'bg-status-draft' }
        : { label: tr('Đang mở', 'Open'), dotClass: 'bg-status-warning' }

  return (
    <span className="inline-flex items-center gap-1.5 whitespace-nowrap text-[12.5px] text-ink">
      <span className={`h-1.5 w-1.5 shrink-0 rounded-[1px] ${meta.dotClass}`} />
      <span>{meta.label}</span>
    </span>
  )
}

export function ReorderSuggestionsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()

  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('OPEN')
  const [warehouseId, setWarehouseId] = useState('')
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [generateOpen, setGenerateOpen] = useState(false)
  const [dismissTarget, setDismissTarget] = useState<ReorderSuggestionDto | null>(null)

  const query = useQuery({
    queryKey: ['inventory', 'reorder-suggestions', { page, size, search, status, warehouseId }],
    queryFn: () =>
      phase7OpsApi.listReorderSuggestions({
        page,
        size,
        status: status || undefined,
        warehouseId: warehouseId || undefined,
        search: search.trim() || undefined,
      }),
    retry: false,
  })

  const warehousesQuery = useQuery({
    queryKey: ['masterdata', 'warehouses', 'filter'],
    queryFn: () => masterdataApi.listWarehouses(),
    staleTime: 60_000,
    retry: false,
  })

  const scanMutation = useMutation({
    mutationFn: () => phase7OpsApi.scanReorderSuggestions(),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['inventory', 'reorder-suggestions'] })
      setRowSelection({})
      const summary =
        res.createdCount !== undefined || res.updatedCount !== undefined
          ? tr(
              `Tạo mới ${res.createdCount ?? 0} · Cập nhật ${res.updatedCount ?? 0}`,
              `Created ${res.createdCount ?? 0} · Updated ${res.updatedCount ?? 0}`,
            )
          : undefined
      toast.success(tr('Đã hoàn tất quét tồn kho', 'Reorder scan complete'), summary)
    },
    onError: (err) => {
      if (isEndpointUnavailable(err)) {
        toast.info(
          tr('API chưa sẵn sàng', 'Endpoint not live yet'),
          tr(
            'POST /api/v1/inventory/reorder-suggestions/scan chưa được triển khai.',
            'POST /api/v1/inventory/reorder-suggestions/scan is not yet deployed.',
          ),
        )
        return
      }
      toast.error(
        tr('Quét tồn kho thất bại', 'Scan failed'),
        extractApiErrorMessage(err).message,
      )
    },
  })

  const items = query.data?.items ?? []
  const selectedRows = items.filter((r) => Boolean(rowSelection[r.id]))
  const eligibleRows = selectedRows.filter((r) => r.status.toUpperCase() === 'OPEN')
  const skippedCount = selectedRows.length - eligibleRows.length

  const generatePrMutation = useMutation({
    mutationFn: () => phase7OpsApi.generateDraftPrs(eligibleRows.map((r) => r.id)),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['inventory', 'reorder-suggestions'] })
      queryClient.invalidateQueries({ queryKey: ['purchasing', 'requisitions'] })
      setGenerateOpen(false)
      setRowSelection({})
      const detail =
        res.createdPrNos && res.createdPrNos.length > 0
          ? res.createdPrNos.join(', ')
          : tr(
              `Đã chuyển đổi ${res.convertedCount ?? eligibleRows.length} đề xuất.`,
              `Converted ${res.convertedCount ?? eligibleRows.length} suggestions.`,
            )
      toast.success(tr('Đã tạo PR nháp tự động', 'Draft PRs generated'), detail)
    },
    onError: (err) => {
      toast.error(
        tr('Không thể tạo PR nháp', 'Unable to generate Draft PRs'),
        extractApiErrorMessage(err).message,
      )
    },
  })

  const dismissMutation = useMutation({
    mutationFn: ({ id, reason }: { id: string; reason?: string }) =>
      phase7OpsApi.dismissReorderSuggestion(id, reason),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['inventory', 'reorder-suggestions'] })
      setDismissTarget(null)
      setRowSelection({})
      toast.success(tr('Đã bỏ qua đề xuất nhập hàng', 'Suggestion dismissed'))
    },
    onError: (err) => {
      toast.error(
        tr('Không thể bỏ qua đề xuất', 'Unable to dismiss suggestion'),
        extractApiErrorMessage(err).message,
      )
    },
  })

  const endpointPending = query.error ? isEndpointUnavailable(query.error) : false
  const parsedError = query.error && !endpointPending ? extractApiErrorMessage(query.error) : null

  const columns = useMemo<ColumnDef<ReorderSuggestionDto>[]>(
    () => [
      {
        id: 'select',
        header: ({ table }) => (
          <input
            type="checkbox"
            checked={table.getIsAllPageRowsSelected()}
            onChange={table.getToggleAllPageRowsSelectedHandler()}
            aria-label={tr('Chọn tất cả đề xuất', 'Select all suggestions')}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        cell: ({ row }) => (
          <input
            type="checkbox"
            checked={row.getIsSelected()}
            onChange={row.getToggleSelectedHandler()}
            aria-label={tr(
              `Chọn ${row.original.sku ?? row.original.productId}`,
              `Select ${row.original.sku ?? row.original.productId}`,
            )}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      {
        accessorKey: 'warehouseCode',
        header: tr('Kho', 'Warehouse'),
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] font-medium text-ink-secondary">
            {row.original.warehouseCode ?? '—'}
          </span>
        ),
        meta: { minWidth: 96 },
      },
      {
        accessorKey: 'sku',
        header: 'SKU',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.sku ?? '—'}
          </span>
        ),
        meta: { minWidth: 120 },
      },
      {
        accessorKey: 'productName',
        header: tr('Sản phẩm', 'Product'),
        cell: ({ row }) => (
          <span
            className="block max-w-[220px] truncate text-ink"
            title={row.original.productName ?? ''}
          >
            {row.original.productName ?? '—'}
          </span>
        ),
        meta: { minWidth: 185 },
      },
      {
        accessorKey: 'preferredSupplierName',
        header: tr('NCC ưu tiên', 'Preferred Supplier'),
        cell: ({ row }) => (
          <span
            className="block max-w-[170px] truncate text-ink-secondary"
            title={row.original.preferredSupplierName ?? ''}
          >
            {row.original.preferredSupplierName ?? '—'}
          </span>
        ),
        meta: { minWidth: 150 },
      },
      {
        accessorKey: 'availableQty',
        header: tr('Khả dụng', 'Available'),
        cell: ({ row }) => (
          <span className="tabular-nums text-status-danger">{row.original.availableQty}</span>
        ),
        meta: { minWidth: 90, align: 'right' },
      },
      {
        accessorKey: 'incomingPoQty',
        header: tr('Đang về (PO)', 'Incoming PO'),
        cell: ({ row }) => (
          <span className="tabular-nums text-ink-secondary">{row.original.incomingPoQty}</span>
        ),
        meta: { minWidth: 100, align: 'right' },
      },
      {
        accessorKey: 'minStockLevel',
        header: tr('Mức tối thiểu', 'Min Stock'),
        cell: ({ row }) => (
          <span className="tabular-nums text-ink-secondary">{row.original.minStockLevel}</span>
        ),
        meta: { minWidth: 96, align: 'right' },
      },
      {
        accessorKey: 'suggestedQty',
        header: tr('SL đề xuất', 'Suggested Qty'),
        cell: ({ row }) => (
          <span className="tabular-nums font-semibold text-brand">
            {row.original.suggestedQty}
          </span>
        ),
        meta: { minWidth: 105, align: 'right' },
      },
      {
        accessorKey: 'status',
        header: tr('Trạng thái', 'Status'),
        cell: ({ row }) => (
          <div className="space-y-0.5">
            <ReorderStatusDot status={row.original.status} />
            {row.original.generatedPrNo && (
              <div className="font-mono text-[10.5px] text-ink-muted">
                {row.original.generatedPrNo}
              </div>
            )}
          </div>
        ),
        meta: { minWidth: 120 },
      },
      {
        id: 'actions',
        header: tr('Thao tác', 'Actions'),
        enableSorting: false,
        cell: ({ row }) =>
          row.original.status.toUpperCase() === 'OPEN' ? (
            <PermissionGate permission="purchasing:pr:write">
              <Button
                size="xs"
                variant="ghost"
                onClick={() => setDismissTarget(row.original)}
              >
                <XCircle className="h-3 w-3 text-status-danger" strokeWidth={1.7} />
                {tr('Bỏ qua', 'Dismiss')}
              </Button>
            </PermissionGate>
          ) : (
            <span className="text-[11px] text-ink-muted">—</span>
          ),
        meta: { minWidth: 96, align: 'right' },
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
            {tr('Quét đề xuất nhập hàng tự động', 'Auto-Reorder Scanner')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Phát hiện SKU có (Tồn khả dụng + Đang về từ PO) < Mức tối thiểu và gom thành PR nháp.',
              'Identify SKUs where (Available + Incoming PO) < Min Stock and batch-generate Draft PRs.',
            )}
          </p>
        </div>

        <Button
          variant="primary"
          loading={scanMutation.isPending}
          onClick={() => scanMutation.mutate()}
        >
          <Radar className="h-3.5 w-3.5" strokeWidth={1.8} />
          {tr('Chạy quét tồn kho', 'Run Scan')}
        </Button>
      </div>

      {/* Calm sapphire notice if backend endpoint not yet live */}
      {endpointPending && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-[4px] border border-brand/25 bg-brand-subtle/70 px-3.5 py-2.5 text-[12.5px] text-ink-secondary">
          <div className="flex min-w-0 items-center gap-2">
            <Info className="h-4 w-4 shrink-0 text-brand" strokeWidth={1.7} />
            <span>
              <strong className="font-medium text-ink">
                {tr(
                  'API quét đề xuất nhập hàng chưa sẵn sàng trên máy chủ.',
                  'Auto-Reorder API is not live yet.',
                )}
              </strong>{' '}
              {tr(
                'Sẵn sàng kết nối /api/v1/inventory/reorder-suggestions ngay khi backend Phase 7 hoàn tất.',
                'Ready to connect to /api/v1/inventory/reorder-suggestions once Phase 7 backend is deployed.',
              )}
            </span>
          </div>
          <Button size="xs" variant="secondary" onClick={() => query.refetch()}>
            <RotateCcw className="h-3 w-3" strokeWidth={1.7} />
            {tr('Thử lại', 'Retry')}
          </Button>
        </div>
      )}

      {/* Formula strip */}
      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface px-3.5 py-2 text-[12px] text-ink-secondary">
        <span className="font-medium text-ink">{tr('Công thức:', 'Formula:')}</span>
        <code className="rounded-[2px] border border-border bg-canvas px-1.5 py-0.5 font-mono text-[11px] text-ink">
          netAvailable = available + incomingPO
        </code>
        <span>→</span>
        <code className="rounded-[2px] border border-border bg-canvas px-1.5 py-0.5 font-mono text-[11px] text-ink">
          suggestedQty = max(minStock × 2 − netAvailable, minStock)
        </code>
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
            placeholder={tr('Tìm SKU hoặc tên sản phẩm...', 'Search SKU or product name...')}
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] focus:border-brand focus:outline-none"
          />
        </div>

        <select
          value={warehouseId}
          onChange={(e) => {
            setWarehouseId(e.target.value)
            setPage(0)
            setRowSelection({})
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
            setRowSelection({})
          }}
          aria-label={tr('Lọc theo trạng thái đề xuất', 'Filter by status')}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
        >
          <option value="">{tr('Tất cả trạng thái', 'All statuses')}</option>
          <option value="OPEN">{tr('Đang mở', 'Open')}</option>
          <option value="CONVERTED">{tr('Đã tạo PR', 'Converted')}</option>
          <option value="DISMISSED">{tr('Đã bỏ qua', 'Dismissed')}</option>
        </select>

        {(search || warehouseId || status !== 'OPEN') && (
          <Button
            size="sm"
            variant="ghost"
            onClick={() => {
              setSearch('')
              setWarehouseId('')
              setStatus('OPEN')
              setPage(0)
              setRowSelection({})
            }}
          >
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            {tr('Đặt lại', 'Reset')}
          </Button>
        )}
      </div>

      {/* Bulk Action Bar */}
      <BulkActionBar
        selectedCount={selectedRows.length}
        breakdownText={tr(
          `${eligibleRows.length} đề xuất hợp lệ${skippedCount > 0 ? `, ${skippedCount} bỏ qua` : ''}`,
          `${eligibleRows.length} eligible${skippedCount > 0 ? `, ${skippedCount} skipped` : ''}`,
        )}
        onClear={() => setRowSelection({})}
        actions={
          <PermissionGate permission="purchasing:pr:write">
            <Button
              size="xs"
              variant="primary"
              disabled={eligibleRows.length === 0}
              onClick={() => setGenerateOpen(true)}
            >
              <FilePlus2 className="h-3 w-3" strokeWidth={1.8} />
              {tr('Tạo PR nháp', 'Generate Draft PRs')}
            </Button>
          </PermissionGate>
        }
      />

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
        emptyTitle={tr(
          'Không có đề xuất nhập hàng nào khớp bộ lọc.',
          'No reorder suggestions match the current filter.',
        )}
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{
          page,
          size,
          totalElements: query.data?.totalElements ?? 0,
          totalPages: query.data?.totalPages ?? 1,
          onPageChange: (p) => {
            setPage(p)
            setRowSelection({})
          },
          onPageSizeChange: (s) => {
            setSize(s)
            setPage(0)
            setRowSelection({})
          },
        }}
      />

      {/* Generate Draft PRs Confirm Dialog */}
      <ConfirmActionDialog
        open={generateOpen}
        title={tr(
          `Tạo PR nháp từ ${eligibleRows.length} đề xuất?`,
          `Generate Draft PRs from ${eligibleRows.length} suggestion(s)?`,
        )}
        impactSummary={tr(
          'Hệ thống sẽ tự động gom nhóm các SKU đang mở theo chi nhánh / nhà cung cấp ưu tiên và tạo các Yêu cầu mua hàng (PR) ở trạng thái Nháp.',
          'Selected OPEN suggestions will be grouped by branch / preferred supplier and converted atomically into Draft Purchase Requisitions.',
        )}
        confirmLabel={tr('Tạo PR nháp', 'Generate Draft PRs')}
        loading={generatePrMutation.isPending}
        onCancel={() => setGenerateOpen(false)}
        onConfirm={() => {
          generatePrMutation.mutate()
        }}
      />

      {/* Dismiss Confirm Dialog */}
      <ConfirmActionDialog
        open={dismissTarget !== null}
        title={tr('Bỏ qua đề xuất nhập hàng?', 'Dismiss reorder suggestion?')}
        tone="danger"
        reasonRequired
        reasonPlaceholder={tr(
          'VD: Sản phẩm sắp ngừng kinh doanh hoặc đang kiểm kê...',
          'e.g., SKU scheduled for phase-out or awaiting count...',
        )}
        impactSummary={
          dismissTarget && (
            <p>
              {tr('Đề xuất cho sản phẩm', 'Suggestion for SKU')}{' '}
              <strong className="font-mono">{dismissTarget.sku}</strong>{' '}
              {tr('tại kho', 'at warehouse')}{' '}
              <strong className="font-mono">{dismissTarget.warehouseCode}</strong>{' '}
              {tr(
                '(SL đề xuất:',
                '(Suggested qty:',
              )}{' '}
              <strong className="tabular-nums">{dismissTarget.suggestedQty}</strong>){' '}
              {tr('sẽ được chuyển sang trạng thái Đã bỏ qua.', 'will be marked as DISMISSED.')}
            </p>
          )
        }
        confirmLabel={tr('Bỏ qua đề xuất', 'Dismiss')}
        loading={dismissMutation.isPending}
        onCancel={() => setDismissTarget(null)}
        onConfirm={({ reason }) => {
          if (!dismissTarget) return
          dismissMutation.mutate({ id: dismissTarget.id, reason })
        }}
      />
    </div>
  )
}
