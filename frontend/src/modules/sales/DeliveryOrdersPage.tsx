import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import { Download, Printer } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { salesApi, type DeliveryOrderDto } from '@/api/salesApi'
import {
  BulkActionBar,
  ConfirmActionDialog,
  DataTable,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'

/**
 * Bulk selection intentionally limited to Print PDF / Export (NO blind bulk confirm).
 */
export function DeliveryOrdersPage() {
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [target, setTarget] = useState<DeliveryOrderDto | null>(null)

  const query = useQuery({
    queryKey: ['sales', 'deliveries', { page, size }],
    queryFn: () => salesApi.listDeliveries({ page, size }),
    retry: false,
  })

  const confirmMutation = useMutation({
    mutationFn: (id: string) => salesApi.confirmDelivery(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['sales'] })
      queryClient.invalidateQueries({ queryKey: ['inventory'] })
      setTarget(null)
    },
  })

  const columns = useMemo<ColumnDef<DeliveryOrderDto>[]>(
    () => [
      {
        id: 'select',
        header: ({ table }) => (
          <input
            type="checkbox"
            checked={table.getIsAllPageRowsSelected()}
            onChange={table.getToggleAllPageRowsSelectedHandler()}
            aria-label="Select all deliveries"
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        cell: ({ row }) => (
          <input
            type="checkbox"
            checked={row.getIsSelected()}
            onChange={row.getToggleSelectedHandler()}
            aria-label={`Select ${row.original.doNo}`}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      { accessorKey: 'doNo', header: 'DO No.', cell: ({ row }) => <span className="font-mono text-[12px] font-medium text-brand">{row.original.doNo}</span>, meta: { minWidth: 130 } },
      { accessorKey: 'soNo', header: 'SO Ref', cell: ({ row }) => <span className="font-mono text-[11.5px] text-ink-secondary">{row.original.soNo}</span>, meta: { minWidth: 120 } },
      { accessorKey: 'customerName', header: 'Customer', cell: ({ row }) => <span className="block max-w-[240px] truncate text-ink">{row.original.customerName}</span>, meta: { minWidth: 200 } },
      { accessorKey: 'warehouseCode', header: 'Warehouse', cell: ({ row }) => <span className="font-mono text-[11.5px] text-ink-secondary">{row.original.warehouseCode}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'deliveryDate', header: 'Date', cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.deliveryDate}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'status', header: 'Status', cell: ({ row }) => <StatusIndicator status={row.original.status} />, meta: { minWidth: 120 } },
      {
        id: 'actions',
        header: 'Actions',
        enableSorting: false,
        meta: { minWidth: 100, align: 'right' },
        cell: ({ row }) =>
          row.original.status === 'DRAFT' ? (
            <PermissionGate permission="inventory:do:confirm">
              <Button size="xs" variant="primary" onClick={() => setTarget(row.original)}>Confirm</Button>
            </PermissionGate>
          ) : null,
      },
    ],
    [],
  )

  const selectedCount = Object.values(rowSelection).filter(Boolean).length
  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="border-b border-border pb-3">
        <h1 className="text-[20px] font-semibold tracking-tight text-ink">Delivery Orders (DO)</h1>
        <p className="mt-0.5 text-[13px] text-ink-secondary">
          Confirming deducts on-hand & reserved stock, stamps MAC, and posts DR 5010 COGS / CR 1200 Inventory.
        </p>
      </div>

      <BulkActionBar
        selectedCount={selectedCount}
        onClear={() => setRowSelection({})}
        actions={
          <>
            <Button size="xs" variant="secondary"><Printer className="h-3 w-3" strokeWidth={1.7} />Print PDF</Button>
            <Button size="xs" variant="secondary"><Download className="h-3 w-3" strokeWidth={1.7} />Export</Button>
          </>
        }
      />

      <DataTable
        data={query.data?.items ?? []}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle="No delivery orders found. Connect Sales/DO API (#29)."
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: (p) => { setPage(p); setRowSelection({}) }, onPageSizeChange: (s) => { setSize(s); setPage(0); setRowSelection({}) } }}
      />

      <ConfirmActionDialog
        open={Boolean(target)}
        title={`Confirm Delivery Order ${target?.doNo}?`}
        impactSummary="Deducts on-hand & reserved stock, stamps Moving Average Cost, appends immutable Stock Ledger OUT movement, and posts DR 5010 COGS / CR 1200 Inventory."
        confirmLabel="Confirm Delivery"
        tone="primary"
        loading={confirmMutation.isPending}
        onCancel={() => setTarget(null)}
        onConfirm={() => {
          if (target) confirmMutation.mutate(target.id)
        }}
      />
    </div>
  )
}
