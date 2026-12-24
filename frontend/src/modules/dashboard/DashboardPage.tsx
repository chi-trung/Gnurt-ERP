import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  AlertTriangle,
  ArrowRight,
  Building2,
  ClipboardCheck,
  CreditCard,
  Info,
  PackageMinus,
  RotateCcw,
  TrendingDown,
  TrendingUp,
  Wallet,
  type LucideIcon,
} from 'lucide-react'
import { reportingApi } from '@/api/reportingApi'
import { CurrencyText } from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { UI_TEXT } from '@/i18n/messages'
import { useLocaleStore } from '@/stores/localeStore'
import { cn } from '@/lib/utils'

interface KpiCardProps {
  label: string
  value: React.ReactNode
  subtext?: string
  icon: LucideIcon
  accentBar: string
  iconBg: string
  to?: string
}

function KpiCard({
  label,
  value,
  subtext,
  icon: Icon,
  accentBar,
  iconBg,
  to,
}: KpiCardProps) {
  const content = (
    <div className="relative flex h-full flex-col justify-between overflow-hidden rounded-[5px] border border-border bg-surface p-4 transition-colors hover:border-border-strong">
      <div className={cn('absolute inset-x-0 top-0 h-[2px]', accentBar)} />
      <div className="flex items-start justify-between gap-3">
        <div className="text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
          {label}
        </div>
        <div className={cn('flex h-7 w-7 shrink-0 items-center justify-center rounded-[4px]', iconBg)}>
          <Icon className="h-3.5 w-3.5" strokeWidth={1.8} />
        </div>
      </div>
      <div className="mt-2.5 text-[22px] font-semibold leading-tight tabular-nums text-ink">
        {value}
      </div>
      {subtext && (
        <div className="mt-1.5 text-[11.5px] text-ink-secondary">{subtext}</div>
      )}
    </div>
  )
  return to ? <Link to={to}>{content}</Link> : content
}

export function DashboardPage() {
  const locale = useLocaleStore((s) => s.locale)
  const t = UI_TEXT[locale]

  const query = useQuery({
    queryKey: ['reporting', 'dashboard', 'summary'],
    queryFn: reportingApi.getDashboardSummary,
    retry: false,
  })

  const summary = query.data

  return (
    <div className="min-w-0 space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3.5">
        <div>
          <h1 className="text-[21px] font-semibold tracking-tight text-ink">
            {t.dashboardTitle}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">{t.dashboardSub}</p>
        </div>
        <Button variant="secondary" size="sm" onClick={() => query.refetch()}>
          <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.7} />
          {t.refresh}
        </Button>
      </div>

      {/* Calm, non-aggressive offline notice (replaces loud bold red [NETWORK_ERROR]) */}
      {query.error && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-[5px] border border-border-strong bg-surface px-4 py-2.5 text-[12.5px] text-ink-secondary">
          <div className="flex items-center gap-2.5">
            <Info className="h-4 w-4 shrink-0 text-brand" strokeWidth={1.7} />
            <span>
              <span className="font-medium text-ink">{t.apiOfflineTitle}.</span>{' '}
              {t.apiOfflineHint}
            </span>
          </div>
          <Button size="xs" variant="secondary" onClick={() => query.refetch()}>
            <RotateCcw className="h-3 w-3" strokeWidth={1.7} />
            {t.retry}
          </Button>
        </div>
      )}

      {/* Balanced 4-Column KPI Grid with refined accent hairlines */}
      <div className="grid grid-cols-2 gap-3.5 lg:grid-cols-4">
        <KpiCard
          label={t.kpiRevenue}
          value={query.isLoading ? '—' : <CurrencyText value={summary?.revenueMtd} />}
          subtext={t.kpiRevenueSub}
          icon={TrendingUp}
          accentBar="bg-brand"
          iconBg="bg-brand-subtle text-brand"
          to="/accounting/reports"
        />
        <KpiCard
          label={t.kpiCogs}
          value={query.isLoading ? '—' : <CurrencyText value={summary?.cogsMtd} />}
          subtext={t.kpiCogsSub}
          icon={TrendingDown}
          accentBar="bg-[#475569]"
          iconBg="bg-surface-muted text-ink-secondary"
          to="/accounting/reports"
        />
        <KpiCard
          label={t.kpiGrossProfit}
          value={query.isLoading ? '—' : <CurrencyText value={summary?.grossProfitMtd} />}
          subtext={t.kpiGrossProfitSub}
          icon={Wallet}
          accentBar="bg-status-success"
          iconBg="bg-[#eef7f1] text-status-success"
          to="/accounting/reports"
        />
        <KpiCard
          label={t.kpiPending}
          value={query.isLoading ? '—' : (summary?.pendingApprovalsCount ?? '—')}
          subtext={t.kpiPendingSub}
          icon={ClipboardCheck}
          accentBar="bg-status-info"
          iconBg="bg-[#eef3fd] text-status-info"
          to="/approvals"
        />
        <KpiCard
          label={t.kpiAr}
          value={query.isLoading ? '—' : <CurrencyText value={summary?.arTotal} />}
          subtext={
            summary
              ? `${summary.overdueArCount} ${locale === 'vi' ? 'hóa đơn quá hạn' : 'overdue'}`
              : t.kpiArSub
          }
          icon={CreditCard}
          accentBar="bg-status-closed"
          iconBg="bg-[#edf6f5] text-status-closed"
          to="/sales/invoices"
        />
        <KpiCard
          label={t.kpiAp}
          value={query.isLoading ? '—' : <CurrencyText value={summary?.apTotal} />}
          subtext={t.kpiApSub}
          icon={AlertTriangle}
          accentBar="bg-status-warning"
          iconBg="bg-[#fbf4ea] text-status-warning"
          to="/purchasing/bills"
        />
        <KpiCard
          label={t.kpiLowStock}
          value={query.isLoading ? '—' : (summary?.lowStockCount ?? '—')}
          subtext={t.kpiLowStockSub}
          icon={PackageMinus}
          accentBar="bg-status-danger"
          iconBg="bg-[#fbf0f0] text-status-danger"
          to="/inventory/balances"
        />
        <KpiCard
          label={t.kpiBranches}
          value="2 / 3"
          subtext={t.kpiBranchesSub}
          icon={Building2}
          accentBar="bg-brand-bright"
          iconBg="bg-brand-subtle text-brand"
          to="/masterdata/warehouses"
        />
      </div>

      {/* Quick Visual ERP Workflow Map — makes navigation immediately intuitive */}
      <div className="grid grid-cols-1 gap-3 lg:grid-cols-3">
        {[
          {
            title: locale === 'vi' ? 'Luồng mua hàng (P2P)' : 'Procure-to-Pay (P2P)',
            color: 'bg-brand',
            steps: [
              { label: locale === 'vi' ? 'Yêu cầu (PR)' : 'PR', to: '/purchasing/requisitions' },
              { label: locale === 'vi' ? 'Đơn mua (PO)' : 'PO', to: '/purchasing/orders' },
              { label: locale === 'vi' ? 'Nhập kho (GRN)' : 'GRN', to: '/inventory/grns' },
              { label: locale === 'vi' ? 'Hóa đơn NCC' : 'Bill', to: '/purchasing/bills' },
            ],
          },
          {
            title: locale === 'vi' ? 'Luồng bán hàng (O2C)' : 'Order-to-Cash (O2C)',
            color: 'bg-status-success',
            steps: [
              { label: locale === 'vi' ? 'Báo giá' : 'Quote', to: '/sales/quotations' },
              { label: locale === 'vi' ? 'Đơn bán (SO)' : 'SO', to: '/sales/orders' },
              { label: locale === 'vi' ? 'Xuất kho (DO)' : 'DO', to: '/sales/deliveries' },
              { label: locale === 'vi' ? 'Hóa đơn bán' : 'Invoice', to: '/sales/invoices' },
            ],
          },
          {
            title: locale === 'vi' ? 'Kế toán & Báo cáo' : 'Accounting & Reports',
            color: 'bg-status-closed',
            steps: [
              { label: locale === 'vi' ? 'Thu / Chi' : 'Payments', to: '/accounting/payments' },
              { label: locale === 'vi' ? 'Bút toán' : 'Journals', to: '/accounting/journals' },
              { label: locale === 'vi' ? 'Khóa kỳ' : 'Periods', to: '/accounting/periods' },
              { label: locale === 'vi' ? 'Báo cáo' : 'Reports', to: '/accounting/reports' },
            ],
          },
        ].map((flow) => (
          <div
            key={flow.title}
            className="rounded-[5px] border border-border bg-surface p-3.5"
          >
            <div className="mb-2.5 flex items-center gap-2">
              <span className={cn('h-2 w-2 rounded-[2px]', flow.color)} />
              <span className="text-[11.5px] font-semibold uppercase tracking-wide text-ink-secondary">
                {flow.title}
              </span>
            </div>
            <div className="flex flex-wrap items-center gap-1.5">
              {flow.steps.map((step, idx) => (
                <span key={step.to} className="inline-flex items-center gap-1.5">
                  {idx > 0 && <ArrowRight className="h-3 w-3 text-ink-muted" />}
                  <Link
                    to={step.to}
                    className="rounded-[3px] border border-border bg-surface-muted px-2 py-1 text-[12px] font-medium text-ink transition-colors hover:border-brand/40 hover:bg-brand-subtle hover:text-brand"
                  >
                    {step.label}
                  </Link>
                </span>
              ))}
            </div>
          </div>
        ))}
      </div>

      {/* Alert Tables */}
      <div className="grid grid-cols-1 gap-4 xl:grid-cols-2">
        <div className="min-w-0 overflow-hidden rounded-[5px] border border-border bg-surface">
          <div className="flex items-center justify-between border-b border-border bg-surface-muted px-4 py-2.5">
            <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              {t.lowStockTitle}
            </span>
            <Link
              to="/inventory/balances"
              className="inline-flex items-center gap-1 text-[11.5px] font-medium text-brand hover:underline"
            >
              {t.viewAll} <ArrowRight className="h-3 w-3" />
            </Link>
          </div>
          <div className="erp-scroll overflow-x-auto">
            <table className="w-full border-collapse text-left text-[12.5px]">
              <thead className="border-b border-border text-[11px] font-semibold uppercase text-ink-muted">
                <tr>
                  <th className="px-4 py-2">{t.warehouse}</th>
                  <th className="px-4 py-2">SKU</th>
                  <th className="px-4 py-2 text-right">{t.available}</th>
                  <th className="px-4 py-2 text-right">{t.min}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {(summary?.lowStockAlerts ?? []).length === 0 ? (
                  <tr>
                    <td colSpan={4} className="px-4 py-8 text-center text-ink-muted">
                      {t.noLowStock}
                    </td>
                  </tr>
                ) : (
                  summary!.lowStockAlerts.map((item) => (
                    <tr key={item.id} className="h-[38px] hover:bg-surface-muted/60">
                      <td className="px-4 font-mono text-[11.5px] text-ink-secondary">{item.warehouseCode}</td>
                      <td className="px-4 font-mono text-[12px] font-medium text-brand">{item.sku}</td>
                      <td className="px-4 text-right font-medium tabular-nums text-status-danger">{item.availableQty}</td>
                      <td className="px-4 text-right tabular-nums text-ink-secondary">{item.minStockLevel}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>

        <div className="min-w-0 overflow-hidden rounded-[5px] border border-border bg-surface">
          <div className="flex items-center justify-between border-b border-border bg-surface-muted px-4 py-2.5">
            <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              {t.overdueTitle}
            </span>
            <Link
              to="/sales/invoices"
              className="inline-flex items-center gap-1 text-[11.5px] font-medium text-brand hover:underline"
            >
              {t.viewAll} <ArrowRight className="h-3 w-3" />
            </Link>
          </div>
          <div className="erp-scroll overflow-x-auto">
            <table className="w-full border-collapse text-left text-[12.5px]">
              <thead className="border-b border-border text-[11px] font-semibold uppercase text-ink-muted">
                <tr>
                  <th className="px-4 py-2">{t.invoiceNo}</th>
                  <th className="px-4 py-2">{t.customer}</th>
                  <th className="px-4 py-2 text-right">{t.days}</th>
                  <th className="px-4 py-2 text-right">{t.outstanding}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {(summary?.overdueInvoices ?? []).length === 0 ? (
                  <tr>
                    <td colSpan={4} className="px-4 py-8 text-center text-ink-muted">
                      {t.noOverdue}
                    </td>
                  </tr>
                ) : (
                  summary!.overdueInvoices.map((inv) => (
                    <tr key={inv.id} className="h-[38px] hover:bg-surface-muted/60">
                      <td className="px-4 font-mono text-[12px] font-medium text-brand">{inv.invoiceNo}</td>
                      <td className="max-w-[180px] truncate px-4 text-ink">{inv.customerName}</td>
                      <td className="px-4 text-right tabular-nums text-status-danger">{inv.daysOverdue}d</td>
                      <td className="px-4 text-right"><CurrencyText value={inv.outstandingAmount} /></td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>
  )
}
