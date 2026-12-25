import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Download, RotateCcw, Search } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { inventoryApi, type StockBalanceDto } from '@/api/inventoryApi'
import { CurrencyText, DataTable, PermissionGate } from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { downloadExcelExport } from '@/lib/excelDownload'
import { useAuthStore } from '@/stores/authStore'
import { useLocaleStore } from '@/stores/localeStore'
import { cn } from '@/lib/utils'

export function StockBalancesPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const canReadCost = useAuthStore((s) => s.hasPermission('inventory:cost:read'))
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [lowStockOnly, setLowStockOnly] = useState(false)

  const query = useQuery({
    queryKey: ['inventory', 'balances', { page, size, search, lowStockOnly }],
    queryFn: () =>
      inventoryApi.listBalances({
        page,
        size,
        search: search.trim() || undefined,
        lowStockOnly: lowStockOnly || undefined,
      }),
    retry: false,
  })

  const columns = useMemo<ColumnDef<StockBalanceDto>[]>(() => {
    const cols: ColumnDef<StockBalanceDto>[] = [
      {
        accessorKey: 'warehouseCode',
        header: 'Warehouse',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] font-medium text-ink-secondary">
            {row.original.warehouseCode}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'sku',
        header: 'SKU',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.sku}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'productName',
        header: 'Product',
        cell: ({ row }) => (
          <span
            className="block max-w-[240px] truncate text-ink"
            title={row.original.productName}
          >
            {row.original.productName}
          </span>
        ),
        meta: { minWidth: 200 },
      },
      {
        accessorKey: 'onHandQty',
        header: 'On Hand',
        cell: ({ row }) => <span className="tabular-nums">{row.original.onHandQty}</span>,
        meta: { minWidth: 96, align: 'right' },
      },
      {
        accessorKey: 'reservedQty',
        header: 'Reserved',
        cell: ({ row }) => (
          <span className="tabular-nums text-ink-secondary">{row.original.reservedQty}</span>
        ),
        meta: { minWidth: 96, align: 'right' },
      },
      {
        accessorKey: 'availableQty',
        header: 'Available',
        cell: ({ row }) => (
          <span
            className={cn(
              'tabular-nums font-medium',
              row.original.isLowStock ? 'text-status-danger' : 'text-ink',
            )}
          >
            {row.original.availableQty}
          </span>
        ),
        meta: { minWidth: 96, align: 'right' },
      },
    ]

    if (canReadCost) {
      cols.push({
        accessorKey: 'movingAvgCost',
        header: 'Moving Avg Cost',
        cell: ({ row }) => <CurrencyText value={row.original.movingAvgCost} />,
        meta: { minWidth: 140, align: 'right' },
      })
    }

    cols.push({
      accessorKey: 'uomCode',
      header: 'UoM',
      cell: ({ row }) => (
        <span className="font-mono text-[11.5px] text-ink-secondary">
          {row.original.uomCode}
        </span>
      ),
      meta: { minWidth: 70 },
    })

    return cols
  }, [canReadCost])

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Tồn kho hiện tại', 'Stock Balances')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Theo dõi tồn kho theo từng kho hàng. Tồn khả dụng = Tồn thực tế − Đang giữ chỗ.',
              'Real-time inventory per warehouse. Available = On Hand − Reserved.',
            )}
          </p>
        </div>
        <PermissionGate permission="reporting:export:execute">
          <Button
            variant="secondary"
            onClick={() =>
              void downloadExcelExport(
                '/reporting/exports/inventory-valuation',
                'inventory-valuation.xlsx',
                locale === 'vi',
              )
            }
          >
            <Download className="h-3.5 w-3.5" strokeWidth={1.7} />
            {tr('Xuất Excel', 'Export Excel')}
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
            placeholder={tr('Tìm mã SKU hoặc tên sản phẩm...', 'Search SKU or product name...')}
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] focus:border-brand focus:outline-none"
          />
        </div>
        <label className="inline-flex h-[32px] cursor-pointer items-center gap-2 rounded-[3px] border border-border px-2.5 text-[12px] text-ink">
          <input
            type="checkbox"
            checked={lowStockOnly}
            onChange={(e) => { setLowStockOnly(e.target.checked); setPage(0) }}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
          {tr('Chỉ hiện hàng sắp hết', 'Low stock only')}
        </label>
        {(search || lowStockOnly) && (
          <Button size="sm" variant="ghost" onClick={() => { setSearch(''); setLowStockOnly(false); setPage(0) }}>
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            {tr('Đặt lại', 'Reset')}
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
        emptyTitle={tr('Chưa có dữ liệu tồn kho.', 'No stock balances loaded.')}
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
