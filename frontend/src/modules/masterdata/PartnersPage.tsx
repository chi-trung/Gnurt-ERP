import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import { Download, Plus, RotateCcw, Search } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi, type PartnerDto } from '@/api/masterdataApi'
import {
  BulkActionBar,
  CurrencyText,
  DataTable,
  PermissionGate,
  StatusIndicator,
} from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { cn } from '@/lib/utils'

type PartnerTab = 'CUSTOMERS' | 'SUPPLIERS'

export function PartnersPage() {
  const tr = useTr()
  const [tab, setTab] = useState<PartnerTab>('CUSTOMERS')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})

  const query = useQuery({
    queryKey: ['masterdata', 'partners', tab, { page, size, search }],
    queryFn: () =>
      tab === 'CUSTOMERS'
        ? masterdataApi.listCustomers({
            page,
            size,
            search: search.trim() || undefined,
          })
        : masterdataApi.listSuppliers({
            page,
            size,
            search: search.trim() || undefined,
          }),
    retry: false,
  })

  const columns = useMemo<ColumnDef<PartnerDto>[]>(() => {
    const cols: ColumnDef<PartnerDto>[] = [
      {
        id: 'select',
        header: ({ table }) => (
          <input
            type="checkbox"
            checked={table.getIsAllPageRowsSelected()}
            onChange={table.getToggleAllPageRowsSelectedHandler()}
            aria-label="Select all partners"
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        cell: ({ row }) => (
          <input
            type="checkbox"
            checked={row.getIsSelected()}
            onChange={row.getToggleSelectedHandler()}
            aria-label={`Select ${row.original.code}`}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
      },
      {
        accessorKey: 'code',
        header: 'Code',
        cell: ({ row }) => (
          <span className="font-mono text-[12px] font-medium text-brand">
            {row.original.code}
          </span>
        ),
        meta: { minWidth: 110 },
      },
      {
        accessorKey: 'name',
        header: tab === 'CUSTOMERS' ? 'Customer Name' : 'Supplier Name',
        cell: ({ row }) => (
          <span
            className="block max-w-[260px] truncate font-medium text-ink"
            title={row.original.name}
          >
            {row.original.name}
          </span>
        ),
        meta: { minWidth: 220 },
      },
      {
        accessorKey: 'email',
        header: 'Email',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.email ?? '—'}
          </span>
        ),
        meta: { minWidth: 180 },
      },
      {
        accessorKey: 'paymentTermsDays',
        header: 'Terms',
        cell: ({ row }) => (
          <span className="tabular-nums text-ink-secondary">
            Net {row.original.paymentTermsDays}
          </span>
        ),
        meta: { minWidth: 90 },
      },
    ]

    if (tab === 'CUSTOMERS') {
      cols.push({
        accessorKey: 'creditLimit',
        header: 'Credit Limit',
        cell: ({ row }) => <CurrencyText value={row.original.creditLimit} />,
        meta: { minWidth: 140, align: 'right' },
      })
    }

    cols.push({
      accessorKey: 'isActive',
      header: 'Status',
      cell: ({ row }) => (
        <StatusIndicator status={row.original.isActive ? 'ACTIVE' : 'INACTIVE'} />
      ),
      meta: { minWidth: 100 },
    })

    return cols
  }, [tab])

  const selectedCount = Object.values(rowSelection).filter(Boolean).length
  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Khách hàng & nhà cung cấp', 'Customers & Suppliers')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Quản lý đối tác kinh doanh, điều khoản thanh toán và hạn mức công nợ.',
              'Manage B2B trading partners, payment terms, and customer credit limits.',
            )}
          </p>
        </div>

        <PermissionGate permission="masterdata:partner:write">
          <Button variant="primary">
            <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
            {tab === 'CUSTOMERS'
              ? tr('Thêm khách hàng', 'New Customer')
              : tr('Thêm nhà cung cấp', 'New Supplier')}
          </Button>
        </PermissionGate>
      </div>

      {/* Tabs */}
      <div className="flex items-center gap-1 border-b border-border">
        {(['CUSTOMERS', 'SUPPLIERS'] as PartnerTab[]).map((t) => (
          <button
            key={t}
            type="button"
            onClick={() => {
              setTab(t)
              setPage(0)
              setRowSelection({})
            }}
            className={cn(
              '-mb-px border-b-2 px-3 py-2 text-[12.5px] font-medium transition-colors',
              tab === t
                ? 'border-brand text-brand'
                : 'border-transparent text-ink-secondary hover:text-ink',
            )}
          >
            {t === 'CUSTOMERS'
              ? tr('Khách hàng (Phải thu)', 'Customers (AR)')
              : tr('Nhà cung cấp (Phải trả)', 'Suppliers (AP)')}
          </button>
        ))}
      </div>

      {/* Filter Bar */}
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
            placeholder={`Search ${tab.toLowerCase()}...`}
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
          />
        </div>
        {search && (
          <Button
            size="sm"
            variant="ghost"
            onClick={() => {
              setSearch('')
              setPage(0)
            }}
          >
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            Reset
          </Button>
        )}
      </div>

      <BulkActionBar
        selectedCount={selectedCount}
        onClear={() => setRowSelection({})}
        actions={
          <Button size="xs" variant="secondary">
            <Download className="h-3 w-3" strokeWidth={1.7} />
            Export Selected
          </Button>
        }
      />

      <DataTable
        data={query.data?.items ?? []}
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
        emptyTitle={`No ${tab.toLowerCase()} found. Connect Master Data API (#22) to load records.`}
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
    </div>
  )
}
