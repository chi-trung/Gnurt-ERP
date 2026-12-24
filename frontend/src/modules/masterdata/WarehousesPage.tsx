import { useMemo } from 'react'
import { useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi, type WarehouseDto } from '@/api/masterdataApi'
import { DataTable, PermissionGate, StatusIndicator } from '@/components/erp'
import { Button } from '@/components/ui/Button'

export function WarehousesPage() {
  const query = useQuery({
    queryKey: ['masterdata', 'warehouses'],
    queryFn: masterdataApi.listWarehouses,
    retry: false,
  })

  const columns = useMemo<ColumnDef<WarehouseDto>[]>(
    () => [
      {
        accessorKey: 'code',
        header: 'Code',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.code}
          </span>
        ),
        meta: { minWidth: 120 },
      },
      {
        accessorKey: 'name',
        header: 'Warehouse Name',
        cell: ({ row }) => <span className="font-medium text-ink">{row.original.name}</span>,
        meta: { minWidth: 220 },
      },
      {
        accessorKey: 'branchCode',
        header: 'Branch',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.branchCode}
          </span>
        ),
        meta: { minWidth: 100 },
      },
      {
        accessorKey: 'address',
        header: 'Address',
        cell: ({ row }) => (
          <span className="block max-w-[300px] truncate text-ink-secondary">
            {row.original.address ?? '—'}
          </span>
        ),
        meta: { minWidth: 220 },
      },
      {
        accessorKey: 'isActive',
        header: 'Status',
        cell: ({ row }) => (
          <StatusIndicator status={row.original.isActive ? 'ACTIVE' : 'INACTIVE'} />
        ),
        meta: { minWidth: 100 },
      },
    ],
    [],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            Warehouses
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            Multi-branch storage locations (`WH-HCM-01`, `WH-HCM-02`, `WH-HN-01`).
          </p>
        </div>

        <PermissionGate permission="masterdata:warehouse:manage">
          <Button variant="primary">
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            New Warehouse
          </Button>
        </PermissionGate>
      </div>

      <DataTable
        data={query.data ?? []}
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
        emptyTitle="No warehouses loaded. Connect Master Data API (#5)."
      />
    </div>
  )
}
