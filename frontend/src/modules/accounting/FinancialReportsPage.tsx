import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Download } from 'lucide-react'
import { accountingApi, type AgingRowDto, type TrialBalanceRowDto } from '@/api/accountingApi'
import { CurrencyText, DataTable } from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { useTr } from '@/i18n/useTr'
import { cn } from '@/lib/utils'

type ReportTab = 'TRIAL_BALANCE' | 'PNL' | 'AR_AGING' | 'AP_AGING'

export function FinancialReportsPage() {
  const tr = useTr()
  const [tab, setTab] = useState<ReportTab>('TRIAL_BALANCE')

  const tbQuery = useQuery({ queryKey: ['accounting', 'reports', 'tb'], queryFn: accountingApi.getTrialBalance, enabled: tab === 'TRIAL_BALANCE', retry: false })
  const pnlQuery = useQuery({ queryKey: ['accounting', 'reports', 'pnl'], queryFn: accountingApi.getProfitAndLoss, enabled: tab === 'PNL', retry: false })
  const arQuery = useQuery({ queryKey: ['accounting', 'reports', 'ar'], queryFn: accountingApi.getArAging, enabled: tab === 'AR_AGING', retry: false })
  const apQuery = useQuery({ queryKey: ['accounting', 'reports', 'ap'], queryFn: accountingApi.getApAging, enabled: tab === 'AP_AGING', retry: false })

  const tbColumns = useMemo<ColumnDef<TrialBalanceRowDto>[]>(
    () => [
      { accessorKey: 'accountCode', header: 'Code', cell: ({ row }) => <span className="font-mono text-[12px] font-semibold text-brand">{row.original.accountCode}</span>, meta: { minWidth: 100 } },
      { accessorKey: 'accountName', header: 'Account Name', cell: ({ row }) => <span className="text-ink">{row.original.accountName}</span>, meta: { minWidth: 220 } },
      { accessorKey: 'accountType', header: 'Type', cell: ({ row }) => <span className="font-mono text-[11px] text-ink-secondary">{row.original.accountType}</span>, meta: { minWidth: 110 } },
      { accessorKey: 'totalDebit', header: 'Debit (VND)', cell: ({ row }) => <CurrencyText value={row.original.totalDebit} />, meta: { minWidth: 140, align: 'right' } },
      { accessorKey: 'totalCredit', header: 'Credit (VND)', cell: ({ row }) => <CurrencyText value={row.original.totalCredit} />, meta: { minWidth: 140, align: 'right' } },
    ],
    [],
  )

  const agingColumns = useMemo<ColumnDef<AgingRowDto>[]>(
    () => [
      { accessorKey: 'partnerCode', header: 'Code', cell: ({ row }) => <span className="font-mono text-[12px] text-brand">{row.original.partnerCode}</span>, meta: { minWidth: 100 } },
      { accessorKey: 'partnerName', header: 'Partner', cell: ({ row }) => <span className="block max-w-[220px] truncate text-ink">{row.original.partnerName}</span>, meta: { minWidth: 180 } },
      { accessorKey: 'current', header: 'Current', cell: ({ row }) => <CurrencyText value={row.original.current} />, meta: { minWidth: 120, align: 'right' } },
      { accessorKey: 'days1To30', header: '1–30d', cell: ({ row }) => <CurrencyText value={row.original.days1To30} />, meta: { minWidth: 110, align: 'right' } },
      { accessorKey: 'days31To60', header: '31–60d', cell: ({ row }) => <CurrencyText value={row.original.days31To60} />, meta: { minWidth: 110, align: 'right' } },
      { accessorKey: 'days61To90', header: '61–90d', cell: ({ row }) => <CurrencyText value={row.original.days61To90} />, meta: { minWidth: 110, align: 'right' } },
      { accessorKey: 'days90Plus', header: '90+d', cell: ({ row }) => <CurrencyText value={row.original.days90Plus} />, meta: { minWidth: 110, align: 'right' } },
      { accessorKey: 'total', header: 'Total', cell: ({ row }) => <CurrencyText value={row.original.total} className="font-semibold" />, meta: { minWidth: 130, align: 'right' } },
    ],
    [],
  )

  const pnl = pnlQuery.data

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {tr('Báo cáo tài chính', 'Financial Reports')}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            {tr(
              'Tổng hợp trực tiếp từ các bút toán kép đã ghi sổ.',
              'Live statements computed directly from posted double-entry Journal Lines.',
            )}
          </p>
        </div>
        <Button variant="secondary">
          <Download className="h-3.5 w-3.5" strokeWidth={1.7} />{tr('Xuất Excel', 'Export Excel')}
        </Button>
      </div>

      <div className="flex flex-wrap items-center gap-1 border-b border-border">
        {(
          [
            ['TRIAL_BALANCE', tr('Bảng cân đối thử', 'Trial Balance')],
            ['PNL', tr('Kết quả kinh doanh (Lãi / Lỗ)', 'Profit & Loss')],
            ['AR_AGING', tr('Tuổi nợ phải thu', 'AR Aging')],
            ['AP_AGING', tr('Tuổi nợ phải trả', 'AP Aging')],
          ] as const
        ).map(([key, label]) => (
          <button
            key={key}
            type="button"
            onClick={() => setTab(key)}
            className={cn(
              '-mb-px border-b-2 px-3 py-2 text-[12.5px] font-medium',
              tab === key ? 'border-brand text-brand' : 'border-transparent text-ink-secondary hover:text-ink',
            )}
          >
            {label}
          </button>
        ))}
      </div>

      {tab === 'TRIAL_BALANCE' && (
        <DataTable data={tbQuery.data ?? []} columns={tbColumns} loading={tbQuery.isLoading} emptyTitle="Connect Accounting Reports API (#28) to load Trial Balance." />
      )}

      {tab === 'PNL' && (
        <div className="max-w-[560px] rounded-[4px] border border-border bg-surface">
          <div className="border-b border-border bg-canvas px-4 py-2 text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
            Income Statement (P&L)
          </div>
          <div className="divide-y divide-border text-[13px]">
            <div className="flex justify-between px-4 py-2.5"><span className="text-ink-secondary">Sales Revenue (4010)</span><CurrencyText value={pnl?.revenue} /></div>
            <div className="flex justify-between px-4 py-2.5"><span className="text-ink-secondary">Less: Sales Returns (4020)</span><CurrencyText value={pnl?.salesReturns} /></div>
            <div className="flex justify-between px-4 py-2.5"><span className="text-ink-secondary">Cost of Goods Sold (5010)</span><CurrencyText value={pnl?.cogs} /></div>
            <div className="flex justify-between bg-canvas/50 px-4 py-2.5 font-semibold"><span>Gross Profit</span><CurrencyText value={pnl?.grossProfit} /></div>
            <div className="flex justify-between px-4 py-2.5"><span className="text-ink-secondary">Operating Expenses</span><CurrencyText value={pnl?.operatingExpenses} /></div>
            <div className="flex justify-between bg-brand-subtle px-4 py-3 text-[14px] font-semibold"><span>Net Profit</span><CurrencyText value={pnl?.netProfit} /></div>
          </div>
        </div>
      )}

      {tab === 'AR_AGING' && (
        <DataTable data={arQuery.data ?? []} columns={agingColumns} loading={arQuery.isLoading} emptyTitle="Connect Accounting Reports API (#28) to load AR Aging." />
      )}

      {tab === 'AP_AGING' && (
        <DataTable data={apQuery.data ?? []} columns={agingColumns} loading={apQuery.isLoading} emptyTitle="Connect Accounting Reports API (#28) to load AP Aging." />
      )}
    </div>
  )
}
