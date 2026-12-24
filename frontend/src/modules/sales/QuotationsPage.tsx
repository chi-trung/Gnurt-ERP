import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { salesApi, type QuotationDto } from '@/api/salesApi'
import { CurrencyText, DataTable, PermissionGate, StatusIndicator } from '@/components/erp'
import { Button } from '@/components/ui/Button'

export function QuotationsPage() {
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)

  const query = useQuery({
    queryKey: ['sales', 'quotations', { page, size }],
    queryFn: () => salesApi.listQuotations({ page, size }),
    retry: false,
  })

  const columns = useMemo<ColumnDef<QuotationDto>[]>(
    () => [
      {
        accessorKey: 'qtNo',
        header: 'QT No.',
        cell: ({ row }) => <span className="font-mono text-[12px] font-medium text-brand">{row.original.qtNo}</span>,
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'customerName',
        header: 'Customer',
        cell: ({ row }) => <span className="block max-w-[240px] truncate text-ink">{row.original.customerName}</span>,
        meta: { minWidth: 200 },
      },
      {
        accessorKey: 'validUntil',
        header: 'Valid Until',
        cell: ({ row }) => <span className="whitespace-nowrap tabular-nums text-ink-secondary">{row.original.validUntil}</span>,
        meta: { minWidth: 115 },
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
        meta: { minWidth: 140 },
      },
    ],
    [],
  )

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">Quotations</h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            Price offers sent to B2B customers prior to Sales Order conversion.
          </p>
        </div>
        <PermissionGate permission="sales:quotation:write">
          <Button variant="primary">
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            New Quotation
          </Button>
        </PermissionGate>
      </div>

      <DataTable
        data={query.data?.items ?? []}
        columns={columns}
        loading={query.isLoading}
        error={parsedError ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() } : null}
        emptyTitle="No quotations found. Connect Sales API (#11)."
        pagination={{ page, size, totalElements: query.data?.totalElements ?? 0, totalPages: query.data?.totalPages ?? 1, onPageChange: setPage, onPageSizeChange: (s) => { setSize(s); setPage(0) } }}
      />
    </div>
  )
}
