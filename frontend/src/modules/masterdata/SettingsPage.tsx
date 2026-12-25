import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { extractApiErrorMessage } from '@/api/http'
import { masterdataApi, type SimpleMasterDto } from '@/api/masterdataApi'
import { DataTable, StatusIndicator } from '@/components/erp'
import { translateCategoryName } from '@/i18n/referenceVi'
import { useTr } from '@/i18n/useTr'
import { useLocaleStore } from '@/stores/localeStore'
import { cn } from '@/lib/utils'

type RefTab = 'CATEGORIES' | 'UOMS' | 'TAXES'

export function SettingsPage() {
  const tr = useTr()
  const locale = useLocaleStore((s) => s.locale)
  const [tab, setTab] = useState<RefTab>('CATEGORIES')

  const query = useQuery({
    queryKey: ['masterdata', 'ref', tab],
    queryFn: () => {
      if (tab === 'CATEGORIES') return masterdataApi.listCategories()
      if (tab === 'UOMS') return masterdataApi.listUoms()
      return masterdataApi.listTaxes()
    },
    retry: false,
  })

  const columns = useMemo<ColumnDef<SimpleMasterDto>[]>(() => {
    const cols: ColumnDef<SimpleMasterDto>[] = [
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
        header: 'Name',
        cell: ({ row }) => (
          <span className="font-medium text-ink">
            {tab === 'CATEGORIES'
              ? translateCategoryName(row.original.name, locale)
              : row.original.name}
          </span>
        ),
        meta: { minWidth: 220 },
      },
    ]

    if (tab === 'TAXES') {
      cols.push({
        accessorKey: 'rate',
        header: 'Rate (%)',
        cell: ({ row }) => (
          <span className="tabular-nums text-ink">{row.original.rate ?? '0'}%</span>
        ),
        meta: { minWidth: 100, align: 'right' },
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
  }, [tab, locale])

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null

  return (
    <div className="min-w-0 space-y-4">
      <div className="border-b border-border pb-3">
        <h1 className="text-[20px] font-semibold tracking-tight text-ink">
          {tr('Danh mục, đơn vị tính & thuế', 'Categories, UoMs & Taxes')}
        </h1>
        <p className="mt-0.5 text-[13px] text-ink-secondary">
          {tr('Các bảng danh mục dùng chung cho sản phẩm và dòng chi tiết đơn hàng.', 'Reference tables shared across product catalog and order lines.')}
        </p>
      </div>

      <div className="flex items-center gap-1 border-b border-border">
        {(['CATEGORIES', 'UOMS', 'TAXES'] as RefTab[]).map((t) => (
          <button
            key={t}
            type="button"
            onClick={() => setTab(t)}
            className={cn(
              '-mb-px border-b-2 px-3 py-2 text-[12.5px] font-medium transition-colors',
              tab === t
                ? 'border-brand text-brand'
                : 'border-transparent text-ink-secondary hover:text-ink',
            )}
          >
            {t === 'CATEGORIES' ? tr('Nhóm hàng', 'Categories') : t === 'UOMS' ? tr('Đơn vị tính', 'Units of Measure') : tr('Thuế suất', 'Tax Rates')}
          </button>
        ))}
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
        emptyTitle={tr('Chưa có dữ liệu danh mục.', 'No reference records loaded.')}
      />
    </div>
  )
}
