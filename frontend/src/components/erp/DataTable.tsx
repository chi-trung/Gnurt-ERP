import {
  flexRender,
  getCoreRowModel,
  getSortedRowModel,
  useReactTable,
  type ColumnDef,
  type RowSelectionState,
  type SortingState,
} from '@tanstack/react-table'
import { useState, type ReactNode } from 'react'
import { Info, ArrowDown, ArrowUp, ArrowUpDown, RotateCcw } from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { translateHeader, UI_TEXT } from '@/i18n/messages'
import { useLocaleStore } from '@/stores/localeStore'
import { cn } from '@/lib/utils'

export interface DataTablePagination {
  page: number
  size: number
  totalElements: number
  totalPages: number
  onPageChange: (page: number) => void
  onPageSizeChange: (size: number) => void
}

export interface DataTableError {
  code?: string
  message: string
  traceId?: string
  onRetry?: () => void
}

interface DataTableProps<TData extends { id: string }> {
  data: TData[]
  columns: ColumnDef<TData, unknown>[]
  loading?: boolean
  error?: DataTableError | null
  emptyTitle?: string
  emptyAction?: ReactNode
  enableRowSelection?: boolean
  rowSelection?: RowSelectionState
  onRowSelectionChange?: (next: RowSelectionState) => void
  pagination?: DataTablePagination
  /** Render skeleton row count while loading */
  skeletonRows?: number
  className?: string
}

/**
 * High-density ERP DataTable wrapper (TanStack Table v8).
 * - Internal horizontal scroll ONLY (never blows out page width).
 * - Crisp hairline borders, 38px row height, tabular numerals.
 * - Handles all 4 states: Loading skeleton, Empty, Error w/ traceId, Data.
 * Ref: docs/05-frontend-spec.md#5 & #6
 */
export function DataTable<TData extends { id: string }>({
  data,
  columns,
  loading = false,
  error = null,
  emptyTitle,
  emptyAction,
  enableRowSelection = false,
  rowSelection = {},
  onRowSelectionChange,
  pagination,
  skeletonRows = 6,
  className,
}: DataTableProps<TData>) {
  const [sorting, setSorting] = useState<SortingState>([])
  const locale = useLocaleStore((s) => s.locale)
  const t = UI_TEXT[locale]
  const resolvedEmptyTitle =
    emptyTitle ??
    (locale === 'vi'
      ? 'Không có bản ghi nào khớp với bộ lọc hiện tại.'
      : 'No records match the current filters.')

  const table = useReactTable({
    data,
    columns,
    getRowId: (row) => row.id,
    state: {
      sorting,
      ...(enableRowSelection ? { rowSelection } : {}),
    },
    enableRowSelection,
    onSortingChange: setSorting,
    onRowSelectionChange: enableRowSelection
      ? (updater) => {
          if (!onRowSelectionChange) return
          const next =
            typeof updater === 'function' ? updater(rowSelection) : updater
          onRowSelectionChange(next)
        }
      : undefined,
    getCoreRowModel: getCoreRowModel(),
    getSortedRowModel: getSortedRowModel(),
  })

  const colCount = columns.length || 1
  const rangeStart = pagination
    ? pagination.totalElements === 0
      ? 0
      : pagination.page * pagination.size + 1
    : 0
  const rangeEnd = pagination
    ? Math.min((pagination.page + 1) * pagination.size, pagination.totalElements)
    : 0

  return (
    <div
      className={cn(
        'min-w-0 overflow-hidden rounded-[4px] border border-border bg-surface',
        className,
      )}
    >
      {error && (
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border bg-surface-muted/80 px-4 py-2.5 text-[12px] text-ink-secondary">
          <div className="flex min-w-0 items-center gap-2">
            <Info className="h-4 w-4 shrink-0 text-brand" strokeWidth={1.7} />
            <span className="truncate">
              <span className="font-medium text-ink">
                {error.code === 'NETWORK_ERROR' ? t.apiOfflineTitle : error.message}
              </span>
              {error.code === 'NETWORK_ERROR' && (
                <span className="ml-1.5 text-ink-secondary">{t.apiOfflineHint}</span>
              )}
              {error.traceId && (
                <span className="ml-2 font-mono text-[11px] text-ink-muted">
                  #{error.traceId}
                </span>
              )}
            </span>
          </div>
          {error.onRetry && (
            <Button size="xs" variant="secondary" onClick={error.onRetry}>
              <RotateCcw className="h-3 w-3" strokeWidth={1.7} />
              {t.retry}
            </Button>
          )}
        </div>
      )}

      {/* Strictly internal horizontal scroll */}
      <div className="erp-scroll w-full overflow-x-auto">
        <table className="w-full border-collapse text-left">
          <thead className="sticky top-0 z-10 border-b border-border bg-canvas">
            {table.getHeaderGroups().map((headerGroup) => (
              <tr key={headerGroup.id}>
                {headerGroup.headers.map((header) => {
                  const canSort = header.column.getCanSort()
                  const sorted = header.column.getIsSorted()
                  const meta = header.column.columnDef.meta as
                    | { align?: 'left' | 'right' | 'center'; minWidth?: number }
                    | undefined

                  return (
                    <th
                      key={header.id}
                      style={{
                        minWidth: meta?.minWidth ?? header.getSize(),
                      }}
                      className={cn(
                        'h-[34px] select-none whitespace-nowrap px-3 text-[11px] font-semibold uppercase tracking-wide text-ink-secondary',
                        meta?.align === 'right' && 'text-right',
                        meta?.align === 'center' && 'text-center',
                        canSort && 'cursor-pointer hover:text-ink',
                      )}
                      onClick={
                        canSort
                          ? header.column.getToggleSortingHandler()
                          : undefined
                      }
                    >
                      <span
                        className={cn(
                          'inline-flex items-center gap-1',
                          meta?.align === 'right' && 'flex-row-reverse',
                        )}
                      >
                        {header.isPlaceholder
                          ? null
                          : typeof header.column.columnDef.header === 'string'
                            ? translateHeader(header.column.columnDef.header, locale)
                            : flexRender(
                                header.column.columnDef.header,
                                header.getContext(),
                              )}
                        {canSort &&
                          (sorted === 'asc' ? (
                            <ArrowUp className="h-3 w-3 text-brand" strokeWidth={1.8} />
                          ) : sorted === 'desc' ? (
                            <ArrowDown className="h-3 w-3 text-brand" strokeWidth={1.8} />
                          ) : (
                            <ArrowUpDown className="h-3 w-3 opacity-40" strokeWidth={1.6} />
                          ))}
                      </span>
                    </th>
                  )
                })}
              </tr>
            ))}
          </thead>

          <tbody className="divide-y divide-border">
            {loading ? (
              Array.from({ length: skeletonRows }).map((_, idx) => (
                <tr key={`skeleton-${idx}`} className="h-[38px]">
                  {Array.from({ length: colCount }).map((__, colIdx) => (
                    <td key={`sk-${idx}-${colIdx}`} className="px-3 py-2">
                      <div className="h-3.5 w-3/4 animate-pulse rounded-[2px] bg-surface-muted" />
                    </td>
                  ))}
                </tr>
              ))
            ) : table.getRowModel().rows.length === 0 ? (
              <tr>
                <td colSpan={colCount} className="px-4 py-10 text-center">
                  <p className="text-[13px] text-ink-secondary">{resolvedEmptyTitle}</p>
                  {emptyAction && <div className="mt-3">{emptyAction}</div>}
                </td>
              </tr>
            ) : (
              table.getRowModel().rows.map((row) => (
                <tr
                  key={row.id}
                  data-selected={row.getIsSelected() || undefined}
                  className={cn(
                    'h-[38px] transition-colors',
                    row.getIsSelected()
                      ? 'bg-brand-subtle/70'
                      : 'hover:bg-canvas/70',
                  )}
                >
                  {row.getVisibleCells().map((cell) => {
                    const meta = cell.column.columnDef.meta as
                      | { align?: 'left' | 'right' | 'center'; minWidth?: number }
                      | undefined

                    return (
                      <td
                        key={cell.id}
                        style={{ minWidth: meta?.minWidth }}
                        className={cn(
                          'px-3 py-1.5 text-[12.5px] text-ink',
                          meta?.align === 'right' && 'text-right tabular-nums',
                          meta?.align === 'center' && 'text-center',
                        )}
                      >
                        {flexRender(cell.column.columnDef.cell, cell.getContext())}
                      </td>
                    )
                  })}
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {/* Pagination Footer */}
      {pagination && (
        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border bg-canvas/50 px-3 py-2 text-[12px] text-ink-secondary">
          <div className="tabular-nums">
            {t.showing} <strong className="font-medium text-ink">{rangeStart}</strong>–
            <strong className="font-medium text-ink">{rangeEnd}</strong> {t.of}{' '}
            <strong className="font-medium text-ink">
              {pagination.totalElements}
            </strong>
          </div>

          <div className="flex items-center gap-2">
            <select
              value={pagination.size}
              onChange={(e) => pagination.onPageSizeChange(Number(e.target.value))}
              className="h-[26px] rounded-[3px] border border-border-strong bg-surface px-1.5 text-[11px] tabular-nums text-ink focus:border-brand focus:outline-none"
              aria-label={locale === 'vi' ? 'Số dòng mỗi trang' : 'Rows per page'}
            >
              {[20, 50, 100].map((size) => (
                <option key={size} value={size}>
                  {size} {t.perPage}
                </option>
              ))}
            </select>

            <div className="flex items-center gap-1">
              <Button
                size="xs"
                variant="secondary"
                disabled={pagination.page <= 0}
                onClick={() => pagination.onPageChange(pagination.page - 1)}
              >
                {t.prev}
              </Button>
              <span className="px-2 font-mono text-[11px] tabular-nums text-ink">
                {pagination.page + 1} / {Math.max(pagination.totalPages, 1)}
              </span>
              <Button
                size="xs"
                variant="secondary"
                disabled={pagination.page + 1 >= pagination.totalPages}
                onClick={() => pagination.onPageChange(pagination.page + 1)}
              >
                {t.next}
              </Button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
