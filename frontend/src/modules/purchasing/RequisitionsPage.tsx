import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import { Check, Plus, RotateCcw, Search, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { purchasingApi, type PurchaseRequisitionDto } from '@/api/purchasingApi'
import {
  BulkActionBar,
  ConfirmActionDialog,
  CurrencyText,
  DataTable,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'

export function RequisitionsPage() {
  const tr = useTr()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [bulkMode, setBulkMode] = useState<'approve' | 'reject' | null>(null)

  const query = useQuery({
    queryKey: ['purchasing', 'requisitions', { page, size, search, status }],
    queryFn: () =>
      purchasingApi.listRequisitions({
        page,
        size,
        search: search.trim() || undefined,
        status: status || undefined,
      }),
    retry: false,
  })

  const items = query.data?.items ?? []
  const selectedRows = items.filter((r) => Boolean(rowSelection[r.id]))
  const eligibleCount = selectedRows.filter((r) => r.status === 'PENDING_APPROVAL').length
  const skippedCount = selectedRows.length - eligibleCount

  const columns = useMemo<ColumnDef<PurchaseRequisitionDto>[]>(
    () => [
      {
        id: 'select',
        header: ({ table }) => (
          <input
            type="checkbox"
            checked={table.getIsAllPageRowsSelected()}
            onChange={table.getToggleAllPageRowsSelectedHandler()}
            aria-label="Select all requisitions"
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        cell: ({ row }) => (
          <input
            type="checkbox"
            checked={row.getIsSelected()}
            onChange={row.getToggleSelectedHandler()}
            aria-label={`Select ${row.original.prNo}`}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      {
        accessorKey: 'prNo',
        header: 'PR No.',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.prNo}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'requesterName',
        header: 'Requester',
        cell: ({ row }) => <span className="text-ink">{row.original.requesterName}</span>,
        meta: { minWidth: 160 },
      },
      {
        accessorKey: 'branchCode',
        header: 'Branch',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.branchCode}
          </span>
        ),
        meta: { minWidth: 96 },
      },
      {
        accessorKey: 'neededDate',
        header: 'Needed Date',
        cell: ({ row }) => (
          <span className="whitespace-nowrap tabular-nums text-ink-secondary">
            {row.original.neededDate}
          </span>
        ),
        meta: { minWidth: 115 },
      },
      {
        accessorKey: 'totalEstimatedAmount',
        header: 'Est. Total (VND)',
        cell: ({ row }) => <CurrencyText value={row.original.totalEstimatedAmount} />,
        meta: { minWidth: 140, align: 'right' },
      },
      {
        accessorKey: 'status',
        header: 'Status',
        cell: ({ row }) => <StatusIndicator status={row.original.status} />,
        meta: { minWidth: 150 },
      },
    ],
    [],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Yêu cầu mua hàng', 'Purchase Requisitions')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Đề xuất nhập hàng nội bộ trước khi lập đơn đặt mua gửi nhà cung cấp.',
              'Internal requests to buy inventory prior to issuing Purchase Orders.',
            )}
          </p>
        </div>

        <PermissionGate permission="purchasing:pr:write">
          <Button variant="primary">
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tr('Tạo yêu cầu mua', 'New Requisition')}
          </Button>
        </PermissionGate>
      </div>

      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <div className="relative min-w-[200px] flex-1 sm:max-w-[300px]">
          <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted" strokeWidth={1.7} />
          <input
            type="text"
            value={search}
            onChange={(e) => {
              setSearch(e.target.value)
              setPage(0)
            }}
            placeholder="Search PR number or requester..."
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
          />
        </div>
        <select
          value={status}
          onChange={(e) => {
            setStatus(e.target.value)
            setPage(0)
          }}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
        >
          <option value="">All statuses</option>
          <option value="DRAFT">Draft</option>
          <option value="PENDING_APPROVAL">Pending Approval</option>
          <option value="APPROVED">Approved</option>
          <option value="CONVERTED_TO_PO">Converted to PO</option>
          <option value="REJECTED">Rejected</option>
        </select>
        {(search || status) && (
          <Button size="sm" variant="ghost" onClick={() => { setSearch(''); setStatus(''); setPage(0) }}>
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            Reset
          </Button>
        )}
      </div>

      <BulkActionBar
        selectedCount={selectedRows.length}
        breakdownText={`${eligibleCount} eligible${skippedCount > 0 ? `, ${skippedCount} skipped` : ''}`}
        onClear={() => setRowSelection({})}
        actions={
          <PermissionGate permission="purchasing:pr:approve">
            <Button size="xs" variant="primary" disabled={eligibleCount === 0} onClick={() => setBulkMode('approve')}>
              <Check className="h-3 w-3" strokeWidth={1.8} />
              Bulk Approve
            </Button>
            <Button size="xs" variant="dangerOutline" disabled={eligibleCount === 0} onClick={() => setBulkMode('reject')}>
              <X className="h-3 w-3" strokeWidth={1.8} />
              Bulk Reject
            </Button>
          </PermissionGate>
        }
      />

      <DataTable
        data={items}
        columns={columns}
        loading={query.isLoading}
        error={
          parsedError
            ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() }
            : null
        }
        emptyTitle={tr('Chưa có yêu cầu mua hàng nào.', 'No purchase requisitions found.')}
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{
          page,
          size,
          totalElements: query.data?.totalElements ?? 0,
          totalPages: query.data?.totalPages ?? 1,
          onPageChange: (p) => { setPage(p); setRowSelection({}) },
          onPageSizeChange: (s) => { setSize(s); setPage(0); setRowSelection({}) },
        }}
      />

      <ConfirmActionDialog
        open={bulkMode !== null}
        title={bulkMode === 'approve' ? `Approve ${eligibleCount} PR(s)?` : `Reject ${eligibleCount} PR(s)?`}
        impactSummary={
          bulkMode === 'approve'
            ? 'Approved requisitions become eligible to convert into formal Purchase Orders.'
            : 'Rejected requisitions return to the requester with your reason logged.'
        }
        confirmLabel={bulkMode === 'approve' ? 'Approve' : 'Reject'}
        tone={bulkMode === 'reject' ? 'danger' : 'primary'}
        reasonRequired={bulkMode === 'reject'}
        reasonOptional={bulkMode === 'approve'}
        onCancel={() => setBulkMode(null)}
        onConfirm={() => {
          setBulkMode(null)
          setRowSelection({})
        }}
      />
    </div>
  )
}
