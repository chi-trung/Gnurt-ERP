import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import { Check, Plus, RotateCcw, Search, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { salesApi, type SalesOrderDto } from '@/api/salesApi'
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

export function SalesOrdersPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [bulkMode, setBulkMode] = useState<'approve' | 'reject' | null>(null)

  const query = useQuery({
    queryKey: ['sales', 'orders', { page, size, search, status }],
    queryFn: () => salesApi.listOrders({ page, size, search: search.trim() || undefined, status: status || undefined }),
    retry: false,
  })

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
            aria-label="Select all sales orders"
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        cell: ({ row }) => (
          <input
            type="checkbox"
            checked={row.getIsSelected()}
            onChange={row.getToggleSelectedHandler()}
            aria-label={`Select ${row.original.soNo}`}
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
    [],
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
          <Button variant="primary">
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
            placeholder="Search SO number or customer..."
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] focus:border-brand focus:outline-none"
          />
        </div>
        <select
          value={status}
          onChange={(e) => { setStatus(e.target.value); setPage(0) }}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
        >
          <option value="">All statuses</option>
          <option value="DRAFT">Draft</option>
          <option value="PENDING_APPROVAL">Pending Approval</option>
          <option value="APPROVED">Approved</option>
          <option value="PARTIALLY_DELIVERED">Partially Delivered</option>
          <option value="DELIVERED">Delivered</option>
          <option value="CANCELLED">Cancelled</option>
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
        breakdownText={`${eligibleRows.length} eligible${skippedCount > 0 ? `, ${skippedCount} skipped` : ''}`}
        onClear={() => setRowSelection({})}
        actions={
          <PermissionGate permission="sales:order:approve">
            <Button size="xs" variant="primary" disabled={eligibleRows.length === 0} onClick={() => setBulkMode('approve')}>
              <Check className="h-3 w-3" strokeWidth={1.8} />
              Bulk Approve ({eligibleRows.length})
            </Button>
            <Button size="xs" variant="dangerOutline" disabled={eligibleRows.length === 0} onClick={() => setBulkMode('reject')}>
              <X className="h-3 w-3" strokeWidth={1.8} />
              Bulk Reject ({eligibleRows.length})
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

      <ConfirmActionDialog
        open={bulkMode !== null}
        title={bulkMode === 'approve' ? `Approve ${eligibleRows.length} SO(s)?` : `Reject ${eligibleRows.length} SO(s)?`}
        impactSummary={
          bulkMode === 'approve'
            ? 'Approving validates customer credit limits and reserves available stock in each warehouse.'
            : 'Rejected orders return to Rejected status with your reason logged.'
        }
        confirmLabel={bulkMode === 'approve' ? `Approve ${eligibleRows.length}` : `Reject ${eligibleRows.length}`}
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
