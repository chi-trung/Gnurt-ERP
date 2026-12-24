import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef, RowSelectionState } from '@tanstack/react-table'
import { Check, Download, Plus, RotateCcw, Search, Upload, X } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi, type ProductDto } from '@/api/masterdataApi'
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
import { useAuthStore } from '@/stores/authStore'

export function ProductsPage() {
  const tr = useTr()
  const queryClient = useQueryClient()
  const hasPermission = useAuthStore((s) => s.hasPermission)
  const canReadCost = hasPermission('inventory:cost:read')

  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({})
  const [bulkMode, setBulkMode] = useState<'activate' | 'deactivate' | null>(null)

  const query = useQuery({
    queryKey: ['masterdata', 'products', { page, size, search, statusFilter }],
    queryFn: () =>
      masterdataApi.listProducts({
        page,
        size,
        search: search.trim() || undefined,
        isActive: statusFilter === '' ? undefined : statusFilter === 'ACTIVE',
      }),
    retry: false,
  })

  const items = query.data?.items ?? []
  const selectedIds = useMemo(
    () => Object.keys(rowSelection).filter((id) => rowSelection[id]),
    [rowSelection],
  )

  const bulkMutation = useMutation({
    mutationFn: ({ isActive, reason }: { isActive: boolean; reason?: string }) =>
      masterdataApi.bulkUpdateProductsStatus(selectedIds, isActive, reason),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['masterdata', 'products'] })
      setRowSelection({})
      setBulkMode(null)
    },
  })

  const columns = useMemo<ColumnDef<ProductDto>[]>(() => {
    const base: ColumnDef<ProductDto>[] = [
      {
        id: 'select',
        header: ({ table }) => (
          <input
            type="checkbox"
            checked={table.getIsAllPageRowsSelected()}
            onChange={table.getToggleAllPageRowsSelectedHandler()}
            aria-label="Select all products"
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        cell: ({ row }) => (
          <input
            type="checkbox"
            checked={row.getIsSelected()}
            onChange={row.getToggleSelectedHandler()}
            aria-label={`Select ${row.original.sku}`}
            className="h-3.5 w-3.5 rounded-[2px] border-border-strong accent-brand"
          />
        ),
        enableSorting: false,
        meta: { minWidth: 36, align: 'center' },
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
        accessorKey: 'name',
        header: 'Product Name',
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
        accessorKey: 'categoryName',
        header: 'Category',
        cell: ({ row }) => (
          <span className="text-[12px] text-ink-secondary">
            {row.original.categoryName}
          </span>
        ),
        meta: { minWidth: 130 },
      },
      {
        accessorKey: 'uomCode',
        header: 'UoM',
        cell: ({ row }) => (
          <span className="font-mono text-[11.5px] text-ink-secondary">
            {row.original.uomCode}
          </span>
        ),
        meta: { minWidth: 70 },
      },
    ]

    if (canReadCost) {
      base.push({
        accessorKey: 'standardCost',
        header: 'Std. Cost',
        cell: ({ row }) => <CurrencyText value={row.original.standardCost} />,
        meta: { minWidth: 130, align: 'right' },
      })
    }

    base.push(
      {
        accessorKey: 'salePrice',
        header: 'Sale Price',
        cell: ({ row }) => <CurrencyText value={row.original.salePrice} />,
        meta: { minWidth: 130, align: 'right' },
      },
      {
        accessorKey: 'minStockLevel',
        header: 'Min Stock',
        cell: ({ row }) => (
          <span className="tabular-nums text-ink-secondary">
            {row.original.minStockLevel}
          </span>
        ),
        meta: { minWidth: 96, align: 'right' },
      },
      {
        accessorKey: 'isActive',
        header: 'Status',
        cell: ({ row }) => (
          <StatusIndicator status={row.original.isActive ? 'ACTIVE' : 'INACTIVE'} />
        ),
        meta: { minWidth: 100 },
      },
    )

    return base
  }, [canReadCost])

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Danh sách sản phẩm', 'Products & SKUs')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Danh mục thiết bị công nghệ & văn phòng. Giá vốn tự ẩn với nhân viên kinh doanh.',
              'IT & office equipment catalog. Cost price is hidden for SALES role.',
            )}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button variant="secondary" disabled={items.length === 0}>
            <Download className="h-3.5 w-3.5" strokeWidth={1.7} />
            {tr('Xuất Excel', 'Export Excel')}
          </Button>
          <PermissionGate permission="masterdata:product:write">
            <Button variant="secondary">
              <Upload className="h-3.5 w-3.5" strokeWidth={1.7} />
              {tr('Nhập Excel', 'Import Excel')}
            </Button>
            <Button variant="primary">
              <Plus className="h-3.5 w-3.5" strokeWidth={1.8} />
              {tr('Thêm sản phẩm', 'New Product')}
            </Button>
          </PermissionGate>
        </div>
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
            placeholder="Search SKU or product name..."
            className="h-[32px] w-full rounded-[3px] border border-border-strong bg-surface pl-8 pr-2.5 text-[12.5px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
          />
        </div>

        <select
          value={statusFilter}
          onChange={(e) => {
            setStatusFilter(e.target.value)
            setPage(0)
          }}
          className="h-[32px] rounded-[3px] border border-border-strong bg-surface px-2.5 text-[12.5px] text-ink focus:border-brand focus:outline-none"
          aria-label="Filter by status"
        >
          <option value="">All statuses</option>
          <option value="ACTIVE">Active</option>
          <option value="INACTIVE">Inactive</option>
        </select>

        {(search || statusFilter) && (
          <Button
            size="sm"
            variant="ghost"
            onClick={() => {
              setSearch('')
              setStatusFilter('')
              setPage(0)
            }}
          >
            <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
            Reset
          </Button>
        )}
      </div>

      <BulkActionBar
        selectedCount={selectedIds.length}
        onClear={() => setRowSelection({})}
        actions={
          <PermissionGate permission="masterdata:product:write">
            <Button
              size="xs"
              variant="secondary"
              onClick={() => setBulkMode('activate')}
            >
              <Check className="h-3 w-3" strokeWidth={1.8} />
              Activate
            </Button>
            <Button
              size="xs"
              variant="dangerOutline"
              onClick={() => setBulkMode('deactivate')}
            >
              <X className="h-3 w-3" strokeWidth={1.8} />
              Deactivate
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
            ? {
                code: parsedError.code,
                message: parsedError.message,
                traceId: parsedError.traceId,
                onRetry: () => query.refetch(),
              }
            : null
        }
        emptyTitle={tr('Chưa có sản phẩm nào.', 'No products found.')}
        enableRowSelection
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        pagination={{
          page,
          size,
          totalElements: query.data?.totalElements ?? 0,
          totalPages: query.data?.totalPages ?? 1,
          onPageChange: (nextPage) => {
            setPage(nextPage)
            setRowSelection({})
          },
          onPageSizeChange: (nextSize) => {
            setSize(nextSize)
            setPage(0)
            setRowSelection({})
          },
        }}
      />

      <ConfirmActionDialog
        open={bulkMode !== null}
        title={
          bulkMode === 'activate'
            ? `Activate ${selectedIds.length} product(s)?`
            : `Deactivate ${selectedIds.length} product(s)?`
        }
        impactSummary={
          bulkMode === 'activate'
            ? 'Selected products will become selectable on new Quotations, POs, and SOs.'
            : 'Selected products will be hidden from new document pickers. Historical records remain untouched.'
        }
        confirmLabel={bulkMode === 'activate' ? 'Activate' : 'Deactivate'}
        tone={bulkMode === 'deactivate' ? 'danger' : 'primary'}
        reasonOptional
        loading={bulkMutation.isPending}
        onCancel={() => setBulkMode(null)}
        onConfirm={({ reason }) =>
          bulkMutation.mutate({
            isActive: bulkMode === 'activate',
            reason,
          })
        }
      />
    </div>
  )
}
