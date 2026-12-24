import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  AlertTriangle,
  ArrowRight,
  BookOpen,
  Building2,
  CalendarClock,
  Check,
  ChevronRight,
  ClipboardCheck,
  ClipboardList,
  CreditCard,
  FileSpreadsheet,
  FileText,
  Info,
  PackageCheck,
  PackageMinus,
  Receipt,
  RotateCcw,
  ShoppingCart,
  Store,
  TrendingDown,
  TrendingUp,
  Truck,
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
  icon: LucideIcon
  accentBar: string
  iconBg: string
  to?: string
}

function KpiCard({
  label,
  value,
  icon: Icon,
  accentBar,
  iconBg,
  to,
}: KpiCardProps) {
  const content = (
    <div className="group relative flex h-full flex-col justify-between overflow-hidden rounded-[6px] border border-border bg-surface px-4 py-3.5 shadow-[0_1px_2px_rgba(15,23,42,0.03)] transition-all hover:border-border-strong hover:shadow-[0_4px_12px_rgba(15,23,42,0.06)]">
      <div className={cn('absolute inset-x-0 top-0 h-[3px]', accentBar)} />
      <div className="flex items-center justify-between gap-2">
        <span className="truncate text-[11px] font-semibold uppercase tracking-wider text-ink-muted">
          {label}
        </span>
        <div className={cn('flex h-7 w-7 shrink-0 items-center justify-center rounded-[4px]', iconBg)}>
          <Icon className="h-3.5 w-3.5" strokeWidth={1.9} />
        </div>
      </div>
      <div className="mt-2.5 text-[22px] font-semibold leading-none tracking-tight tabular-nums text-ink">
        {value}
      </div>
    </div>
  )
  return to ? <Link to={to}>{content}</Link> : content
}

interface WorkflowStep {
  num: string
  label: string
  icon: LucideIcon
  to: string
}

interface WorkflowLane {
  title: string
  headerIcon: LucideIcon
  /** 0-indexed active step. Steps < active are completed (filled); > active are dimmed. */
  activeStep: number
  accentHex: string
  accentBg: string
  accentText: string
  accentSoft: string
  accentBorder: string
  steps: WorkflowStep[]
}

export function DashboardPage() {
  const locale = useLocaleStore((s) => s.locale)
  const t = UI_TEXT[locale]
  const isVi = locale === 'vi'

  const query = useQuery({
    queryKey: ['reporting', 'dashboard', 'summary'],
    queryFn: reportingApi.getDashboardSummary,
    retry: false,
  })

  const summary = query.data
  const hasLiveData = Boolean(summary)

  // Derive visual step progress from real backend data when available;
  // stay cleanly at step 0 (not started / muted) when backend is offline.
  const p2pActive = hasLiveData ? (Number(summary?.apTotal ?? 0) > 0 ? 3 : 1) : 0
  const o2cActive = hasLiveData ? (Number(summary?.revenueMtd ?? 0) > 0 ? 3 : 1) : 0
  const glActive = hasLiveData ? (Number(summary?.grossProfitMtd ?? 0) !== 0 ? 3 : 0) : 0

  const workflows: WorkflowLane[] = [
    {
      title: isVi ? 'Mua hàng · P2P' : 'Purchasing · P2P',
      headerIcon: ShoppingCart,
      activeStep: p2pActive,
      accentHex: 'bg-[#1d4e89]',
      accentBg: 'bg-[#1d4e89]',
      accentText: 'text-[#1d4e89]',
      accentSoft: 'bg-[#eaf2fb]',
      accentBorder: 'border-[#bfd7f2]',
      steps: [
        { num: '01', label: isVi ? 'Yêu cầu mua (PR)' : 'Requisition (PR)', icon: ClipboardList, to: '/purchasing/requisitions' },
        { num: '02', label: isVi ? 'Đơn mua hàng (PO)' : 'Purchase Order', icon: ShoppingCart, to: '/purchasing/orders' },
        { num: '03', label: isVi ? 'Nhập kho (GRN)' : 'Goods Receipt', icon: PackageCheck, to: '/inventory/grns' },
        { num: '04', label: isVi ? 'Hóa đơn NCC' : 'Supplier Bill', icon: Receipt, to: '/purchasing/bills' },
      ],
    },
    {
      title: isVi ? 'Bán hàng · O2C' : 'Sales · O2C',
      headerIcon: Store,
      activeStep: o2cActive,
      accentHex: 'bg-[#15803d]',
      accentBg: 'bg-[#15803d]',
      accentText: 'text-[#15803d]',
      accentSoft: 'bg-[#eaf6ef]',
      accentBorder: 'border-[#b9e1c9]',
      steps: [
        { num: '01', label: isVi ? 'Báo giá (QT)' : 'Quotation (QT)', icon: FileText, to: '/sales/quotations' },
        { num: '02', label: isVi ? 'Đơn bán hàng (SO)' : 'Sales Order (SO)', icon: Store, to: '/sales/orders' },
        { num: '03', label: isVi ? 'Xuất kho (DO)' : 'Delivery Order', icon: Truck, to: '/sales/deliveries' },
        { num: '04', label: isVi ? 'Hóa đơn bán' : 'Sales Invoice', icon: Receipt, to: '/sales/invoices' },
      ],
    },
    {
      title: isVi ? 'Kế toán · GL' : 'Accounting · GL',
      headerIcon: BookOpen,
      activeStep: glActive,
      accentHex: 'bg-[#0f766e]',
      accentBg: 'bg-[#0f766e]',
      accentText: 'text-[#0f766e]',
      accentSoft: 'bg-[#e8f5f3]',
      accentBorder: 'border-[#b8dfda]',
      steps: [
        { num: '01', label: isVi ? 'Thu / Chi công nợ' : 'Payments', icon: CreditCard, to: '/accounting/payments' },
        { num: '02', label: isVi ? 'Bút toán Nợ/Có' : 'Journal Entries', icon: BookOpen, to: '/accounting/journals' },
        { num: '03', label: isVi ? 'Khóa kỳ kế toán' : 'Fiscal Periods', icon: CalendarClock, to: '/accounting/periods' },
        { num: '04', label: isVi ? 'Báo cáo tài chính' : 'Reports', icon: FileSpreadsheet, to: '/accounting/reports' },
      ],
    },
  ]

  return (
    <div className="min-w-0 space-y-5">
      {/* Compact Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <h1 className="text-[21px] font-semibold tracking-tight text-ink">
          {t.dashboardTitle}
        </h1>
        <Button variant="secondary" size="sm" onClick={() => query.refetch()}>
          <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.7} />
          {t.refresh}
        </Button>
      </div>

      {/* Slim Offline Strip */}
      {query.error && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-[5px] border border-[#c8dcf3] bg-[#f4f8fd] px-3.5 py-2 text-[12px] text-ink-secondary">
          <div className="flex items-center gap-2">
            <Info className="h-3.5 w-3.5 shrink-0 text-[#1d4e89]" strokeWidth={1.8} />
            <span>
              <strong className="font-medium text-ink">{t.apiOfflineTitle}</strong>
              {' · '}
              {t.apiOfflineHint}
            </span>
          </div>
          <Button size="xs" variant="secondary" onClick={() => query.refetch()}>
            {t.retry}
          </Button>
        </div>
      )}

      {/* Clean 4×2 KPI Grid (Zero Clutter) */}
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <KpiCard label={t.kpiRevenue} value={query.isLoading ? '—' : <CurrencyText value={summary?.revenueMtd} />} icon={TrendingUp} accentBar="bg-[#1d4e89]" iconBg="bg-[#eaf2fb] text-[#1d4e89]" to="/accounting/reports" />
        <KpiCard label={t.kpiCogs} value={query.isLoading ? '—' : <CurrencyText value={summary?.cogsMtd} />} icon={TrendingDown} accentBar="bg-[#475569]" iconBg="bg-surface-muted text-ink-secondary" to="/accounting/reports" />
        <KpiCard label={t.kpiGrossProfit} value={query.isLoading ? '—' : <CurrencyText value={summary?.grossProfitMtd} />} icon={Wallet} accentBar="bg-[#15803d]" iconBg="bg-[#eaf6ef] text-[#15803d]" to="/accounting/reports" />
        <KpiCard label={t.kpiPending} value={query.isLoading ? '—' : (summary?.pendingApprovalsCount ?? '—')} icon={ClipboardCheck} accentBar="bg-[#1d4ed8]" iconBg="bg-[#eef3fd] text-[#1d4ed8]" to="/approvals" />
        <KpiCard label={t.kpiAr} value={query.isLoading ? '—' : <CurrencyText value={summary?.arTotal} />} icon={CreditCard} accentBar="bg-[#0f766e]" iconBg="bg-[#e8f5f3] text-[#0f766e]" to="/sales/invoices" />
        <KpiCard label={t.kpiAp} value={query.isLoading ? '—' : <CurrencyText value={summary?.apTotal} />} icon={AlertTriangle} accentBar="bg-[#b45309]" iconBg="bg-[#fbf4ea] text-[#b45309]" to="/purchasing/bills" />
        <KpiCard label={t.kpiLowStock} value={query.isLoading ? '—' : (summary?.lowStockCount ?? '—')} icon={PackageMinus} accentBar="bg-[#b91c1c]" iconBg="bg-[#fbf0f0] text-[#b91c1c]" to="/inventory/balances" />
        <KpiCard label={t.kpiBranches} value="2 / 3" icon={Building2} accentBar="bg-[#2563eb]" iconBg="bg-[#eff5ff] text-[#2563eb]" to="/masterdata/warehouses" />
      </div>

      {/* Symmetrical 3-Lane Pipeline with REAL Progress Fill & Dimming */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        {workflows.map((lane) => {
          const HeaderIcon = lane.headerIcon
          const progressPct = hasLiveData
            ? Math.round(((lane.activeStep + 1) / lane.steps.length) * 100)
            : 0

          return (
            <section
              key={lane.title}
              className="flex flex-col overflow-hidden rounded-[6px] border border-border bg-surface shadow-[0_1px_2px_rgba(15,23,42,0.03)]"
            >
              {/* Header + Progress Bar */}
              <div className="border-b border-border px-4 pt-3.5 pb-3">
                <div className="flex items-center justify-between gap-2">
                  <div className="flex min-w-0 items-center gap-2.5">
                    <div className={cn('flex h-8 w-8 shrink-0 items-center justify-center rounded-[5px]', lane.accentSoft, lane.accentText)}>
                      <HeaderIcon className="h-4 w-4" strokeWidth={1.85} />
                    </div>
                    <h2 className="truncate text-[13.5px] font-semibold text-ink">
                      {lane.title}
                    </h2>
                  </div>
                  <span className="shrink-0 font-mono text-[11px] font-medium tabular-nums text-ink-muted">
                    {hasLiveData ? `${lane.activeStep + 1}/${lane.steps.length}` : `0/${lane.steps.length}`}
                  </span>
                </div>

                {/* Progress Track */}
                <div className="mt-3 h-[3px] w-full overflow-hidden rounded-full bg-surface-muted">
                  <div
                    className={cn('h-full rounded-full transition-all duration-300', lane.accentHex)}
                    style={{ width: `${progressPct}%` }}
                  />
                </div>
              </div>

              {/* Clean Airy Steps: Done (filled) → Current (highlighted) → Pending (dimmed) */}
              <div className="flex-1 p-2.5">
                {lane.steps.map((step, idx) => {
                  const StepIcon = step.icon
                  const isLast = idx === lane.steps.length - 1
                  const isDone = hasLiveData && idx < lane.activeStep
                  const isCurrent = hasLiveData
                    ? idx === lane.activeStep
                    : idx === 0

                  return (
                    <Link
                      key={step.to}
                      to={step.to}
                      className={cn(
                        'group relative flex items-center gap-3 rounded-[5px] px-2.5 py-2.5 transition-all',
                        isCurrent
                          ? cn(lane.accentSoft, 'ring-1 ring-inset', lane.accentBorder)
                          : isDone
                            ? 'hover:bg-surface-muted'
                            : 'opacity-55 hover:bg-surface-muted/70 hover:opacity-100',
                      )}
                    >
                      {/* Step Node + Connector Line */}
                      <div className="relative flex w-7 shrink-0 flex-col items-center">
                        <span
                          className={cn(
                            'relative z-10 flex h-7 w-7 items-center justify-center rounded-[5px] font-mono text-[11px] font-semibold tabular-nums transition-colors',
                            isDone && cn(lane.accentBg, 'text-white'),
                            isCurrent && cn(lane.accentBg, 'text-white shadow-[0_0_0_3px_rgba(29,78,137,0.12)]'),
                            !isDone && !isCurrent && 'border border-border-strong bg-surface text-ink-muted',
                          )}
                        >
                          {isDone ? (
                            <Check className="h-3.5 w-3.5" strokeWidth={2.5} />
                          ) : (
                            step.num
                          )}
                        </span>
                        {!isLast && (
                          <span
                            className={cn(
                              'absolute top-7 h-[18px] w-[2px]',
                              isDone ? lane.accentBg : 'bg-border',
                            )}
                          />
                        )}
                      </div>

                      {/* Crisp Single-Line Label Only (Zero Bloat Text) */}
                      <div className="flex min-w-0 flex-1 items-center gap-2">
                        <StepIcon
                          className={cn(
                            'h-3.5 w-3.5 shrink-0',
                            isCurrent ? lane.accentText : 'text-ink-muted',
                          )}
                          strokeWidth={1.8}
                        />
                        <span
                          className={cn(
                            'truncate text-[13px]',
                            isCurrent ? 'font-semibold text-ink' : isDone ? 'font-medium text-ink' : 'font-normal text-ink-secondary',
                          )}
                        >
                          {step.label}
                        </span>
                      </div>

                      {isCurrent ? (
                        <span className={cn('shrink-0 rounded-[3px] px-1.5 py-0.5 text-[10px] font-semibold uppercase tracking-wide', lane.accentBg, 'text-white')}>
                          {isVi ? 'Tiếp' : 'Next'}
                        </span>
                      ) : (
                        <ChevronRight
                          className="h-3.5 w-3.5 shrink-0 text-ink-muted/60 transition-transform group-hover:translate-x-0.5 group-hover:text-ink"
                          strokeWidth={1.8}
                        />
                      )}
                    </Link>
                  )
                })}
              </div>
            </section>
          )
        })}
      </div>

      {/* Bottom Alert Tables */}
      <div className="grid grid-cols-1 gap-4 xl:grid-cols-2">
        <div className="min-w-0 overflow-hidden rounded-[6px] border border-border bg-surface shadow-[0_1px_2px_rgba(15,23,42,0.03)]">
          <div className="flex items-center justify-between border-b border-border bg-surface-muted px-4 py-2">
            <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              {t.lowStockTitle}
            </span>
            <Link to="/inventory/balances" className="inline-flex items-center gap-1 text-[11.5px] font-medium text-brand hover:underline">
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
                    <td colSpan={4} className="px-4 py-7 text-center text-ink-muted">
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

        <div className="min-w-0 overflow-hidden rounded-[6px] border border-border bg-surface shadow-[0_1px_2px_rgba(15,23,42,0.03)]">
          <div className="flex items-center justify-between border-b border-border bg-surface-muted px-4 py-2">
            <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              {t.overdueTitle}
            </span>
            <Link to="/sales/invoices" className="inline-flex items-center gap-1 text-[11.5px] font-medium text-brand hover:underline">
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
                    <td colSpan={4} className="px-4 py-7 text-center text-ink-muted">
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
