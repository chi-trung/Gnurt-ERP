import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import dayjs from 'dayjs'
import { Download, RotateCcw, Search } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { inventoryApi, type StockLedgerDto } from '@/api/inventoryApi'
import { CurrencyText, DataTable } from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { useAuthStore } from '@/stores/authStore'
import { cn } from '@/lib/utils'

/**
 * Append-only immutable Stock Ledger — intentionally NO edit/delete checkboxes.
 */
export function StockLedgerPage() {
  const tr = useTr()
  const canReadCost = useAuthStore((s) => s.hasPermission('inventory:cost:read'))
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [movementType, setMovementType] = useState('')

  const query = useQuery({
    queryKey: ['inventory', 'ledger', { page, size, search, movementType }],
    queryFn: () =>
      inventoryApi.listLedger({
        page,
        size,
        search: search.trim() || undefined,
        movementType: movementType || undefined,
      }),
    retry: false,
  })

  const columns = useMemo<ColumnDef<StockLedgerDto>[]>(() => {
    const cols: ColumnDef<StockLedgerDto>[] = [
      {
        accessorKey: 'movementDate',
        header: 'Date (UTC)',
        cell: ({ row }) => (
          <span className="whitespace-nowrap font-mono text-[11.5px] tabular-nums text-ink-secondary">
            {dayjs(row.original.movementDate).format('YYYY-MM-DD HH:mm')}
          </span>
        ),
        meta: { minWidth: 145 },
      },
      {
        accessorKey: 'warehouseCode',
        header: 'Warehouse',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.warehouseCode}
          </span>
        ),
        meta: { minWidth: 105 },
      },
      {
        accessorKey: 'sku',
        header: 'SKU',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.sku}
          </span>
        ),
        meta: { minWidth: 125 },
      },
      {
        accessorKey: 'movementType',
        header: 'Type',
        cell: ({ row }) => (
          <span className="font-mono text-[11px] font-medium text-ink">
            {row.original.movementType}
          </span>
        ),
        meta: { minWidth: 115 },
      },
      {
        accessorKey: 'qtyDelta',
        header: 'Qty Delta',
        cell: ({ row }) => {
          const val = Number(row.original.qtyDelta)
          return (
            <span
              className={cn(
                'tabular-nums font-medium',
                val < 0 ? 'text-status-danger' : 'text-status-success',
              )}
            >
              {val > 0 ? `+${val}` : val}
            </span>
          )
        },
        meta: { minWidth: 96, align: 'right' },
      },
      {
        accessorKey: 'balanceAfter',
        header: 'Balance After',
        cell: ({ row }) => <span className="tabular-nums">{row.original.balanceAfter}</span>,
        meta: { minWidth: 110, align: 'right' },
      },
    ]

    if (canReadCost) {
      cols.push({
        accessorKey: 'unitCost',
        header: 'Unit Cost',
        cell: ({ row }) => <CurrencyText value={row.original.unitCost} />,
        meta: { minWidth: 130, align: 'right' },
      })
    }

    cols.push({
      accessorKey: 'referenceNo',
      header: 'Reference',
      cell: ({ row }) => (
        <span className="font-mono text-[11.5px] text-brand">{row.original.referenceNo}</span>
      ),
      meta: { minWidth: 130 },
    })

    return cols
  }, [canReadCost])

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Thẻ kho', 'Stock Ledger')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Lịch sử nhập xuất bất biến, chỉ cho phép xuất báo cáo Excel.',
              'Append-only movement history. Immutable once posted — export only.',
            )}
          </p>
        </div>

        <Button variant="secondary" disabled={(query.data?.items.length ?? 0) === 0}>
          <Download className="h-3.5 w-3.5" strokeWidth={1.7} />
          {tr('Xuất Excel', 'Export Excel')}
        </Button>
      </div>

      <div className="flex flex-wrap items-center gap-2 rounded-[4px] border border-border bg-surface p-2.5">
        <div className="relative min-w-[200px] flex-1 sm:max-w-[300px]">
          <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-muted" strokeWidth={1.7} />
          <input
            type="text"
            value={search}
            onChange={(e) => { setSearch(e.target.value); setPage(0) }}
            placeholder="Search SKU or reference..."
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] focus:border-brand focus:outline-none"
          />
        </div>
        <select
          value={movementType}
          onChange={(e) => { setMovementType(e.target.value); setPage(0) }}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] focus:border-brand focus:outline-none"
        >
          <option value="">All types</option>
          <option value="IN">IN</option>
          <option value="OUT">OUT</option>
          <option value="TRANSFER_IN">TRANSFER_IN</option>
          <option value="TRANSFER_OUT">TRANSFER_OUT</option>
          <option value="ADJ_IN">ADJ_IN</option>
          <option value="ADJ_OUT">ADJ_OUT</option>
          <option value="RETURN_IN">RETURN_IN</option>
        </select>
        {(search || movementType) && (
          <Button size="sm" variant="ghost" onClick={() => { setSearch(''); setMovementType(''); setPage(0) }}>
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            Reset
          </Button>
        )}
      </div>

      <DataTable
        data={query.data?.items ?? []}
        columns={columns}
        loading={query.isLoading}
        error={
          parsedError
            ? { code: parsedError.code, message: parsedError.message, traceId: parsedError.traceId, onRetry: () => query.refetch() }
            : null
        }
        emptyTitle={tr('Chưa có phát sinh thẻ kho nào.', 'No ledger movements yet.')}
        pagination={{
          page,
          size,
          totalElements: query.data?.totalElements ?? 0,
          totalPages: query.data?.totalPages ?? 1,
          onPageChange: setPage,
          onPageSizeChange: (s) => { setSize(s); setPage(0) },
        }}
      />
    </div>
  )
}
