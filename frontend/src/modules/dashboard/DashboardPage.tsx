import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  ComposedChart,
  LabelList,
  Line,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import {
  AlertTriangle,
  ArrowRight,
  ArrowUpRight,
  BarChart3,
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
  Plus,
  Receipt,
  RotateCcw,
  ShoppingCart,
  Store,
  TrendingDown,
  TrendingUp,
  Truck,
  Wallet,
  Warehouse,
  type LucideIcon,
} from 'lucide-react'
import { reportingApi } from '@/api/reportingApi'
import { CurrencyText } from '@/components/erp'
import { Button } from '@/components/ui/Button'
import { UI_TEXT } from '@/i18n/messages'
import { useBranchStore } from '@/stores/branchStore'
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
    <div className="group relative flex h-full flex-col justify-between overflow-hidden rounded-[6px] border border-border bg-surface px-4 py-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)] transition-all hover:border-border-strong hover:shadow-[0_4px_12px_rgba(15,23,42,0.06)]">
      <div className={cn('absolute inset-x-0 top-0 h-[3px]', accentBar)} />
      <div className="flex items-center justify-between gap-2">
        <span className="truncate text-[11px] font-semibold uppercase tracking-wider text-ink-muted">
          {label}
        </span>
        <div className={cn('flex h-7 w-7 shrink-0 items-center justify-center rounded-[4px]', iconBg)}>
          <Icon className="h-3.5 w-3.5" strokeWidth={1.9} />
        </div>
      </div>
      <div className="mt-3 text-[22px] font-semibold leading-none tracking-tight tabular-nums text-ink">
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
  activeStep: number
  accentHex: string
  accentBg: string
  accentText: string
  accentSoft: string
  accentBorder: string
  steps: WorkflowStep[]
}

const WAREHOUSE_META = [
  { code: 'WH-HCM-01', nameVi: 'Kho tổng Tân Bình', nameEn: 'Tan Binh Main', branchVi: 'TP.HCM', branchEn: 'HCMC', bar: 'bg-[#1d4e89]' },
  { code: 'WH-HCM-02', nameVi: 'Kho phụ Quận 7', nameEn: 'District 7', branchVi: 'TP.HCM', branchEn: 'HCMC', bar: 'bg-[#0f766e]' },
  { code: 'WH-HN-01', nameVi: 'Kho Cầu Giấy', nameEn: 'Cau Giay', branchVi: 'Hà Nội', branchEn: 'Hanoi', bar: 'bg-[#15803d]' },
]

function formatShortVnd(value: number, isVi: boolean): string {
  const abs = Math.abs(value)
  if (abs >= 1_000_000_000) {
    const n = (value / 1_000_000_000).toLocaleString(isVi ? 'vi-VN' : 'en-US', { maximumFractionDigits: 1 })
    return isVi ? `${n} tỷ` : `${n}B`
  }
  if (abs >= 1_000_000) {
    const n = (value / 1_000_000).toLocaleString(isVi ? 'vi-VN' : 'en-US', { maximumFractionDigits: 1 })
    return isVi ? `${n} tr` : `${n}M`
  }
  if (abs >= 1_000) {
    const n = (value / 1_000).toLocaleString(isVi ? 'vi-VN' : 'en-US', { maximumFractionDigits: 0 })
    return isVi ? `${n} k` : `${n}K`
  }
  return value.toLocaleString(isVi ? 'vi-VN' : 'en-US')
}

function formatFullVnd(value: number, isVi: boolean): string {
  return `${Math.round(value).toLocaleString(isVi ? 'vi-VN' : 'en-US')} ₫`
}

interface FinanceBarDatum {
  key: 'revenue' | 'cogs' | 'profit'
  label: string
  value: number
  ratio: number
  color: string
  softBg: string
}

interface FinanceTooltipProps {
  active?: boolean
  payload?: Array<{ payload: FinanceBarDatum }>
  isVi: boolean
}

function FinanceTooltip({ active, payload, isVi }: FinanceTooltipProps) {
  if (!active || !payload || payload.length === 0) return null
  const item = payload[0].payload
  return (
    <div className="min-w-[190px] rounded-[6px] border border-border-strong bg-surface px-3.5 py-2.5 shadow-[0_8px_24px_rgba(15,23,42,0.12)]">
      <div className="flex items-center gap-2 text-[11.5px] font-medium text-ink-secondary">
        <span className="h-2 w-2 rounded-[2px]" style={{ backgroundColor: item.color }} />
        <span>{item.label}</span>
      </div>
      <div className="mt-1 text-[15px] font-semibold tabular-nums text-ink">
        {formatFullVnd(item.value, isVi)}
      </div>
      <div className="mt-0.5 text-[11px] tabular-nums text-ink-muted">
        {isVi ? 'Tỷ trọng trên doanh thu:' : 'Share of revenue:'}{' '}
        <span className="font-medium text-ink-secondary">
          {item.ratio.toLocaleString(isVi ? 'vi-VN' : 'en-US', { maximumFractionDigits: 1 })}%
        </span>
      </div>
    </div>
  )
}

interface TrendTooltipProps {
  active?: boolean
  label?: string
  payload?: Array<{ dataKey?: string; value?: number; color?: string }>
  isVi: boolean
}

function TrendTooltip({ active, label, payload, isVi }: TrendTooltipProps) {
  if (!active || !payload || payload.length === 0) return null
  const labelMap: Record<string, string> = {
    revenue: isVi ? 'Doanh thu' : 'Revenue',
    cogs: isVi ? 'Giá vốn hàng bán' : 'COGS',
    grossProfit: isVi ? 'Lợi nhuận gộp' : 'Gross Profit',
  }
  return (
    <div className="min-w-[200px] rounded-[6px] border border-border-strong bg-surface px-3.5 py-2.5 shadow-[0_8px_24px_rgba(15,23,42,0.12)]">
      <div className="mb-1.5 border-b border-border pb-1 text-[11.5px] font-semibold text-ink">
        {label}
      </div>
      <div className="space-y-1">
        {payload.map((entry) => (
          <div key={String(entry.dataKey)} className="flex items-center justify-between gap-4 text-[12px]">
            <span className="flex items-center gap-1.5 text-ink-secondary">
              <span className="h-2 w-2 rounded-[2px]" style={{ backgroundColor: entry.color }} />
              {labelMap[String(entry.dataKey)] ?? String(entry.dataKey)}
            </span>
            <span className="font-semibold tabular-nums text-ink">
              {formatFullVnd(Number(entry.value ?? 0), isVi)}
            </span>
          </div>
        ))}
      </div>
    </div>
  )
}

export function DashboardPage() {
  const locale = useLocaleStore((s) => s.locale)
  const branchScope = useBranchStore((s) => s.branchScope)
  const t = UI_TEXT[locale]
  const isVi = locale === 'vi'
  const [chartMode, setChartMode] = useState<'mtd' | 'trend'>('mtd')

  const query = useQuery({
    queryKey: ['reporting', 'dashboard', 'summary', branchScope],
    queryFn: () => reportingApi.getDashboardSummary(branchScope),
    retry: false,
  })

  const trendQuery = useQuery({
    queryKey: ['reporting', 'dashboard', 'trend', branchScope],
    queryFn: () => reportingApi.getDashboardTrend(6, branchScope),
    retry: false,
    enabled: chartMode === 'trend',
  })

  const trendData = (trendQuery.data ?? []).map((pt) => ({
    month: pt.month.replace(/^(\d{4})-(\d{2})$/, (_, y, m) => (isVi ? `T${Number(m)}/${y.slice(2)}` : `${m}/${y.slice(2)}`)),
    revenue: Number(pt.revenue ?? 0),
    cogs: Number(pt.cogs ?? 0),
    grossProfit: Number(pt.grossProfit ?? 0),
  }))

  const summary = query.data
  const hasLiveData = Boolean(summary)

  const p2pActive = hasLiveData ? (Number(summary?.apTotal ?? 0) > 0 ? 3 : 1) : 0
  const o2cActive = hasLiveData ? (Number(summary?.revenueMtd ?? 0) > 0 ? 3 : 1) : 0
  const glActive = hasLiveData ? (Number(summary?.grossProfitMtd ?? 0) !== 0 ? 3 : 0) : 0

  const revenueMtd = Number(summary?.revenueMtd ?? 0)
  const cogsMtd = Number(summary?.cogsMtd ?? 0)
  const grossProfitMtd = Number(summary?.grossProfitMtd ?? 0)
  const cogsRatio = revenueMtd > 0 ? Math.min(100, Math.max(0, (cogsMtd / revenueMtd) * 100)) : 0
  const grossMargin = revenueMtd > 0 ? (grossProfitMtd / revenueMtd) * 100 : 0

  const chartData: FinanceBarDatum[] = hasLiveData
    ? [
        {
          key: 'revenue',
          label: isVi ? 'Doanh thu' : 'Revenue',
          value: revenueMtd,
          ratio: revenueMtd > 0 ? 100 : 0,
          color: '#1d4e89',
          softBg: '#eff6ff',
        },
        {
          key: 'cogs',
          label: isVi ? 'Giá vốn hàng bán' : 'Cost of Goods Sold',
          value: cogsMtd,
          ratio: cogsRatio,
          color: '#64748b',
          softBg: '#f1f5f9',
        },
        {
          key: 'profit',
          label: isVi ? 'Lợi nhuận gộp' : 'Gross Profit',
          value: grossProfitMtd,
          ratio: Math.max(0, grossMargin),
          color: '#15803d',
          softBg: '#f0fdf4',
        },
      ]
    : []

  const workflows: WorkflowLane[] = [
    {
      title: isVi ? 'Quy trình mua hàng' : 'Purchasing Flow',
      headerIcon: ShoppingCart,
      activeStep: p2pActive,
      accentHex: 'bg-[#1d4e89]',
      accentBg: 'bg-[#1d4e89]',
      accentText: 'text-[#1d4e89]',
      accentSoft: 'bg-[#f0f6fc]',
      accentBorder: 'border-[#c8ddf5]',
      steps: [
        { num: '1', label: isVi ? 'Yêu cầu mua hàng' : 'Purchase Requisition', icon: ClipboardList, to: '/purchasing/requisitions' },
        { num: '2', label: isVi ? 'Đơn đặt mua hàng' : 'Purchase Order', icon: ShoppingCart, to: '/purchasing/orders' },
        { num: '3', label: isVi ? 'Phiếu nhập kho' : 'Goods Receipt', icon: PackageCheck, to: '/inventory/grns' },
        { num: '4', label: isVi ? 'Hóa đơn nhà cung cấp' : 'Supplier Bill', icon: Receipt, to: '/purchasing/bills' },
      ],
    },
    {
      title: isVi ? 'Quy trình bán hàng' : 'Sales Flow',
      headerIcon: Store,
      activeStep: o2cActive,
      accentHex: 'bg-[#15803d]',
      accentBg: 'bg-[#15803d]',
      accentText: 'text-[#15803d]',
      accentSoft: 'bg-[#f1f9f4]',
      accentBorder: 'border-[#c4e6d1]',
      steps: [
        { num: '1', label: isVi ? 'Báo giá khách hàng' : 'Sales Quotation', icon: FileText, to: '/sales/quotations' },
        { num: '2', label: isVi ? 'Đơn đặt bán hàng' : 'Sales Order', icon: Store, to: '/sales/orders' },
        { num: '3', label: isVi ? 'Phiếu xuất kho' : 'Delivery Order', icon: Truck, to: '/sales/deliveries' },
        { num: '4', label: isVi ? 'Hóa đơn bán hàng' : 'Sales Invoice', icon: Receipt, to: '/sales/invoices' },
      ],
    },
    {
      title: isVi ? 'Kế toán & báo cáo' : 'Accounting & Reports',
      headerIcon: BookOpen,
      activeStep: glActive,
      accentHex: 'bg-[#0f766e]',
      accentBg: 'bg-[#0f766e]',
      accentText: 'text-[#0f766e]',
      accentSoft: 'bg-[#f0f9f7]',
      accentBorder: 'border-[#c2e4de]',
      steps: [
        { num: '1', label: isVi ? 'Phiếu thu / chi công nợ' : 'Payments & Receipts', icon: CreditCard, to: '/accounting/payments' },
        { num: '2', label: isVi ? 'Bút toán Nợ / Có' : 'Journal Entries', icon: BookOpen, to: '/accounting/journals' },
        { num: '3', label: isVi ? 'Khóa kỳ kế toán' : 'Fiscal Periods', icon: CalendarClock, to: '/accounting/periods' },
        { num: '4', label: isVi ? 'Báo cáo tài chính' : 'Financial Reports', icon: FileSpreadsheet, to: '/accounting/reports' },
      ],
    },
  ]

  const quickActions = [
    { label: isVi ? 'Tạo đơn đặt mua mới' : 'New Purchase Order', to: '/purchasing/orders/new', icon: Plus, color: 'bg-[#eaf2fb] text-[#1d4e89]' },
    { label: isVi ? 'Xem đơn đặt bán hàng' : 'Sales Orders', to: '/sales/orders', icon: Store, color: 'bg-[#eaf6ef] text-[#15803d]' },
    { label: isVi ? 'Hộp thư phê duyệt' : 'Approvals Inbox', to: '/approvals', icon: ClipboardCheck, color: 'bg-[#eef3fd] text-[#1d4ed8]' },
    { label: isVi ? 'Báo cáo tài chính' : 'Financial Reports', to: '/accounting/reports', icon: BarChart3, color: 'bg-[#e8f5f3] text-[#0f766e]' },
  ]

  return (
    <div className="min-w-0 space-y-6 pb-8">
      {/* Compact Header with Live Branch Scope Pill */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3.5">
        <div className="flex flex-wrap items-center gap-2.5">
          <h1 className="text-[22px] font-semibold tracking-tight text-ink">
            {t.dashboardTitle}
          </h1>
          <span className="inline-flex items-center gap-1.5 rounded-[4px] border border-border-strong bg-surface px-2 py-0.5 text-[11px] font-medium text-ink-secondary">
            <span className="h-1.5 w-1.5 rounded-full bg-status-success" />
            {branchScope === 'ALL'
              ? isVi
                ? 'Toàn công ty'
                : 'All Branches'
              : branchScope === 'BR-HCM'
                ? isVi
                  ? 'TP. Hồ Chí Minh'
                  : 'Ho Chi Minh'
                : isVi
                  ? 'Hà Nội'
                  : 'Hanoi'}
          </span>
        </div>
        <Button
          variant="secondary"
          size="sm"
          onClick={() => {
            void query.refetch()
            if (chartMode === 'trend') void trendQuery.refetch()
          }}
        >
          <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.7} />
          {t.refresh}
        </Button>
      </div>

      {/* Calm Offline Notice */}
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

      {/* Section 1: Spacious 4×2 KPI Grid */}
      <div className="grid grid-cols-2 gap-3.5 lg:grid-cols-4">
        <KpiCard label={t.kpiRevenue} value={query.isLoading ? '—' : <CurrencyText value={summary?.revenueMtd} />} icon={TrendingUp} accentBar="bg-[#1d4e89]" iconBg="bg-[#eaf2fb] text-[#1d4e89]" to="/accounting/reports" />
        <KpiCard label={t.kpiCogs} value={query.isLoading ? '—' : <CurrencyText value={summary?.cogsMtd} />} icon={TrendingDown} accentBar="bg-[#475569]" iconBg="bg-surface-muted text-ink-secondary" to="/accounting/reports" />
        <KpiCard label={t.kpiGrossProfit} value={query.isLoading ? '—' : <CurrencyText value={summary?.grossProfitMtd} />} icon={Wallet} accentBar="bg-[#15803d]" iconBg="bg-[#eaf6ef] text-[#15803d]" to="/accounting/reports" />
        <KpiCard label={t.kpiPending} value={query.isLoading ? '—' : (summary?.pendingApprovalsCount ?? '—')} icon={ClipboardCheck} accentBar="bg-[#1d4ed8]" iconBg="bg-[#eef3fd] text-[#1d4ed8]" to="/approvals" />
        <KpiCard label={t.kpiAr} value={query.isLoading ? '—' : <CurrencyText value={summary?.arTotal} />} icon={CreditCard} accentBar="bg-[#0f766e]" iconBg="bg-[#e8f5f3] text-[#0f766e]" to="/sales/invoices" />
        <KpiCard label={t.kpiAp} value={query.isLoading ? '—' : <CurrencyText value={summary?.apTotal} />} icon={AlertTriangle} accentBar="bg-[#b45309]" iconBg="bg-[#fbf4ea] text-[#b45309]" to="/purchasing/bills" />
        <KpiCard label={t.kpiLowStock} value={query.isLoading ? '—' : (summary?.lowStockCount ?? '—')} icon={PackageMinus} accentBar="bg-[#b91c1c]" iconBg="bg-[#fbf0f0] text-[#b91c1c]" to="/inventory/balances" />
        <KpiCard label={t.kpiBranches} value="2 / 3" icon={Building2} accentBar="bg-[#2563eb]" iconBg="bg-[#eff5ff] text-[#2563eb]" to="/masterdata/warehouses" />
      </div>

      {/* Section 2: Symmetrical 3-Lane Connected Pipelines with Progress Fill & Dimming */}
      <div className="space-y-3">
        <h2 className="text-[12px] font-semibold uppercase tracking-wider text-ink-muted">
          {isVi ? 'Tiến trình nghiệp vụ' : 'Core Workflows'}
        </h2>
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
                <div className="border-b border-border px-4 pt-3.5 pb-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex min-w-0 items-center gap-2.5">
                      <div className={cn('flex h-8 w-8 shrink-0 items-center justify-center rounded-[5px]', lane.accentSoft, lane.accentText)}>
                        <HeaderIcon className="h-4 w-4" strokeWidth={1.85} />
                      </div>
                      <h3 className="truncate text-[13.5px] font-semibold text-ink">
                        {lane.title}
                      </h3>
                    </div>
                    <span className="shrink-0 font-mono text-[11px] font-medium tabular-nums text-ink-muted">
                      {hasLiveData ? `${lane.activeStep + 1}/${lane.steps.length}` : `0/${lane.steps.length}`}
                    </span>
                  </div>
                  <div className="mt-3 h-[3px] w-full overflow-hidden rounded-full bg-surface-muted">
                    <div
                      className={cn('h-full rounded-full transition-all duration-300', lane.accentHex)}
                      style={{ width: `${progressPct}%` }}
                    />
                  </div>
                </div>

                <div className="flex-1 p-2.5">
                  {lane.steps.map((step, idx) => {
                    const StepIcon = step.icon
                    const isLast = idx === lane.steps.length - 1
                    const isDone = hasLiveData && idx < lane.activeStep
                    const isCurrent = hasLiveData ? idx === lane.activeStep : idx === 0

                    return (
                      <Link
                        key={step.to}
                        to={step.to}
                        className={cn(
                          'group relative flex items-center gap-3 rounded-[6px] border px-2.5 py-2.5 transition-all',
                          isCurrent
                            ? cn(lane.accentSoft, lane.accentBorder)
                            : isDone
                              ? 'border-transparent hover:bg-surface-muted'
                              : 'border-transparent opacity-55 hover:bg-surface-muted/70 hover:opacity-100',
                        )}
                      >
                        <div className="relative flex w-7 shrink-0 flex-col items-center">
                          <span
                            className={cn(
                              'relative z-10 flex h-7 w-7 items-center justify-center rounded-full text-[12px] font-medium tabular-nums transition-colors',
                              isDone && cn(lane.accentBg, 'text-white'),
                              isCurrent && cn(lane.accentBg, 'text-white'),
                              !isDone && !isCurrent && 'border border-border-strong bg-surface text-ink-muted',
                            )}
                          >
                            {isDone ? <Check className="h-3.5 w-3.5" strokeWidth={2.5} /> : step.num}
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

                        <div className="flex min-w-0 flex-1 items-center gap-2">
                          <StepIcon
                            className={cn('h-3.5 w-3.5 shrink-0', isCurrent ? lane.accentText : 'text-ink-muted')}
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
                          <span className={cn('shrink-0 rounded-[3px] px-1.5 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-white', lane.accentBg)}>
                            {isVi ? 'Tiếp' : 'Next'}
                          </span>
                        ) : (
                          <ChevronRight className="h-3.5 w-3.5 shrink-0 text-ink-muted/60 transition-transform group-hover:translate-x-0.5 group-hover:text-ink" strokeWidth={1.8} />
                        )}
                      </Link>
                    )
                  })}
                </div>
              </section>
            )
          })}
        </div>
      </div>

      {/* Section 3: Visual Analytics Row (Scrollable Depth!) */}
      <div className="space-y-3">
        <h2 className="text-[12px] font-semibold uppercase tracking-wider text-ink-muted">
          {isVi ? 'Phân tích tài chính & kho vận' : 'Analytics & Warehouse Network'}
        </h2>
        <div className="grid grid-cols-1 gap-4 xl:grid-cols-3">
          {/* Revenue / COGS / Gross Profit Chart (2 cols) with MTD <-> 6M Trend Switcher */}
          <div className="overflow-hidden rounded-[6px] border border-border bg-surface shadow-[0_1px_2px_rgba(15,23,42,0.03)] xl:col-span-2">
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-border bg-surface-muted px-4 py-2.5">
              <div className="flex flex-wrap items-center gap-2.5">
                <span className="text-[11.5px] font-semibold uppercase tracking-wide text-ink-secondary">
                  {chartMode === 'mtd'
                    ? isVi
                      ? 'Doanh thu · Giá vốn · Lợi nhuận gộp (Tháng này)'
                      : 'Revenue · COGS · Gross Profit (MTD)'
                    : isVi
                      ? 'Xu hướng tài chính 6 tháng gần nhất'
                      : '6-Month Financial Trend'}
                </span>
                {hasLiveData && chartMode === 'mtd' && (
                  <span className="inline-flex items-center gap-1 rounded-[3px] border border-[#bbf7d0] bg-[#f0fdf4] px-2 py-0.5 text-[11px] font-medium tabular-nums text-[#15803d]">
                    <TrendingUp className="h-3 w-3" strokeWidth={2} />
                    {isVi ? 'Biên lãi gộp:' : 'Margin:'}{' '}
                    {grossMargin.toLocaleString(isVi ? 'vi-VN' : 'en-US', { maximumFractionDigits: 1 })}%
                  </span>
                )}
              </div>

              <div className="inline-flex rounded-[4px] border border-border-strong bg-surface p-0.5 text-[11px]">
                <button
                  type="button"
                  onClick={() => setChartMode('mtd')}
                  className={cn(
                    'rounded-[3px] px-2.5 py-1 font-medium transition-colors',
                    chartMode === 'mtd'
                      ? 'bg-brand text-white'
                      : 'text-ink-secondary hover:text-ink',
                  )}
                >
                  {isVi ? 'Tháng này' : 'MTD'}
                </button>
                <button
                  type="button"
                  onClick={() => setChartMode('trend')}
                  className={cn(
                    'rounded-[3px] px-2.5 py-1 font-medium transition-colors',
                    chartMode === 'trend'
                      ? 'bg-brand text-white'
                      : 'text-ink-secondary hover:text-ink',
                  )}
                >
                  {isVi ? '6 tháng' : '6 Months'}
                </button>
              </div>
            </div>

            <div className="p-4">
              {chartMode === 'trend' ? (
                trendQuery.isLoading ? (
                  <div className="h-[290px] animate-pulse rounded-[4px] bg-surface-muted/60" />
                ) : trendData.length > 0 ? (
                  <div className="space-y-3">
                    <div className="h-[260px] w-full">
                      <ResponsiveContainer width="100%" height="100%">
                        <ComposedChart data={trendData} margin={{ top: 14, right: 16, left: 4, bottom: 4 }}>
                          <CartesianGrid strokeDasharray="3 3" stroke="#e5e9f0" vertical={false} />
                          <XAxis
                            dataKey="month"
                            tick={{ fontSize: 11.5, fill: '#475569', fontWeight: 500 }}
                            axisLine={{ stroke: '#e2e8f0' }}
                            tickLine={false}
                            dy={4}
                          />
                          <YAxis
                            tickFormatter={(v: number) => formatShortVnd(v, isVi)}
                            tick={{ fontSize: 11, fill: '#64748b' }}
                            axisLine={false}
                            tickLine={false}
                            width={58}
                          />
                          <Tooltip
                            cursor={{ fill: 'rgba(29, 78, 137, 0.04)' }}
                            content={<TrendTooltip isVi={isVi} />}
                          />
                          <Bar dataKey="revenue" fill="#1d4e89" radius={[3, 3, 0, 0]} maxBarSize={32} isAnimationActive={false} />
                          <Bar dataKey="cogs" fill="#94a3b8" radius={[3, 3, 0, 0]} maxBarSize={32} isAnimationActive={false} />
                          <Line
                            type="monotone"
                            dataKey="grossProfit"
                            stroke="#15803d"
                            strokeWidth={2.5}
                            dot={{ r: 4, fill: '#15803d', strokeWidth: 2, stroke: '#ffffff' }}
                            isAnimationActive={false}
                          />
                        </ComposedChart>
                      </ResponsiveContainer>
                    </div>
                    <div className="flex flex-wrap items-center justify-center gap-5 border-t border-border pt-2.5 text-[11.5px] text-ink-secondary">
                      <span className="inline-flex items-center gap-1.5"><span className="h-2.5 w-2.5 rounded-[2px] bg-[#1d4e89]" />{isVi ? 'Doanh thu' : 'Revenue'}</span>
                      <span className="inline-flex items-center gap-1.5"><span className="h-2.5 w-2.5 rounded-[2px] bg-[#94a3b8]" />{isVi ? 'Giá vốn hàng bán' : 'COGS'}</span>
                      <span className="inline-flex items-center gap-1.5"><span className="h-0.5 w-4 rounded-full bg-[#15803d]" />{isVi ? 'Lợi nhuận gộp' : 'Gross Profit'}</span>
                    </div>
                  </div>
                ) : (
                  <div className="flex h-[260px] flex-col items-center justify-center rounded-[4px] border border-dashed border-border-strong bg-surface-muted/40 px-4 text-center">
                    <BarChart3 className="h-8 w-8 text-ink-muted/50" strokeWidth={1.5} />
                    <p className="mt-2 text-[12.5px] font-medium text-ink-secondary">
                      {isVi
                        ? 'Biểu đồ 6 tháng tự kích hoạt ngay khi API xu hướng (/dashboard/trend) sẵn sàng'
                        : '6-month trend activates automatically once /dashboard/trend is live'}
                    </p>
                  </div>
                )
              ) : chartData.length > 0 ? (
                <div className="space-y-4">
                  {/* Chart with no black focus border, custom VI tooltip, compact Y-axis & direct bar labels */}
                  <div className="h-[220px] w-full [&_svg]:outline-none [&_.recharts-wrapper]:outline-none">
                    <ResponsiveContainer width="100%" height="100%">
                      <BarChart
                        data={chartData}
                        margin={{ top: 24, right: 20, left: 4, bottom: 4 }}
                        barCategoryGap="28%"
                      >
                        <CartesianGrid strokeDasharray="3 3" stroke="#e5e9f0" vertical={false} />
                        <XAxis
                          dataKey="label"
                          tick={{ fontSize: 12, fill: '#334155', fontWeight: 500 }}
                          axisLine={{ stroke: '#e2e8f0' }}
                          tickLine={false}
                          dy={6}
                        />
                        <YAxis
                          tickFormatter={(v: number) => formatShortVnd(v, isVi)}
                          tick={{ fontSize: 11, fill: '#64748b' }}
                          axisLine={false}
                          tickLine={false}
                          width={58}
                        />
                        <Tooltip
                          cursor={{ fill: 'rgba(29, 78, 137, 0.045)', radius: 4 }}
                          content={<FinanceTooltip isVi={isVi} />}
                        />
                        <Bar dataKey="value" radius={[5, 5, 0, 0]} maxBarSize={76} isAnimationActive={false}>
                          {chartData.map((entry) => (
                            <Cell key={entry.key} fill={entry.color} />
                          ))}
                          <LabelList
                            dataKey="value"
                            position="top"
                            formatter={(v: unknown) => formatShortVnd(Number(v ?? 0), isVi)}
                            style={{ fontSize: 12, fontWeight: 600, fill: '#0f172a' }}
                          />
                        </Bar>
                      </BarChart>
                    </ResponsiveContainer>
                  </div>

                  {/* Clean cost vs profit proportion bar */}
                  <div className="space-y-2 border-t border-border pt-3">
                    <div className="flex items-center justify-between text-[11px] text-ink-muted">
                      <span>{isVi ? 'Cơ cấu trên doanh thu' : 'Revenue breakdown'}</span>
                      <span className="tabular-nums">
                        {isVi
                          ? `Giá vốn ${cogsRatio.toLocaleString('vi-VN', { maximumFractionDigits: 1 })}% · Lãi gộp ${Math.max(0, grossMargin).toLocaleString('vi-VN', { maximumFractionDigits: 1 })}%`
                          : `COGS ${cogsRatio.toFixed(1)}% · Profit ${Math.max(0, grossMargin).toFixed(1)}%`}
                      </span>
                    </div>
                    <div className="flex h-2 w-full overflow-hidden rounded-full bg-surface-muted">
                      <div
                        className="h-full bg-[#64748b] transition-all"
                        style={{ width: `${cogsRatio}%` }}
                      />
                      <div
                        className="h-full bg-[#15803d] transition-all"
                        style={{ width: `${Math.max(0, Math.min(100 - cogsRatio, grossMargin))}%` }}
                      />
                    </div>
                    <div className="grid grid-cols-3 gap-2 pt-1">
                      {chartData.map((item) => (
                        <div
                          key={item.key}
                          className="rounded-[4px] border border-border px-3 py-2"
                          style={{ backgroundColor: item.softBg }}
                        >
                          <div className="flex items-center gap-1.5 text-[11px] text-ink-secondary">
                            <span
                              className="h-2 w-2 shrink-0 rounded-[2px]"
                              style={{ backgroundColor: item.color }}
                            />
                            <span className="truncate">{item.label}</span>
                          </div>
                          <div className="mt-0.5 text-[13px] font-semibold tabular-nums text-ink">
                            {formatFullVnd(item.value, isVi)}
                          </div>
                        </div>
                      ))}
                    </div>
                  </div>
                </div>
              ) : (
                <div className="flex h-[240px] flex-col items-center justify-center rounded-[4px] border border-dashed border-border-strong bg-surface-muted/40 text-center">
                  <BarChart3 className="h-8 w-8 text-ink-muted/50" strokeWidth={1.5} />
                  <p className="mt-2 text-[12.5px] font-medium text-ink-secondary">
                    {isVi ? 'Biểu đồ tự hiển thị khi kết nối máy chủ báo cáo' : 'Chart renders live once Reporting API connects'}
                  </p>
                </div>
              )}
            </div>
          </div>

          {/* Warehouse Network Panel (1 col) */}
          <div className="overflow-hidden rounded-[6px] border border-border bg-surface shadow-[0_1px_2px_rgba(15,23,42,0.03)]">
            <div className="flex items-center justify-between border-b border-border bg-surface-muted px-4 py-2.5">
              <span className="text-[11.5px] font-semibold uppercase tracking-wide text-ink-secondary">
                {isVi ? 'Mạng lưới kho hàng' : 'Warehouse Network'}
              </span>
              <Link to="/masterdata/warehouses" className="text-[11.5px] font-medium text-brand hover:underline">
                {t.viewAll}
              </Link>
            </div>
            <div className="divide-y divide-border p-2">
              {WAREHOUSE_META.map((wh) => (
                <Link
                  key={wh.code}
                  to="/inventory/balances"
                  className="group flex items-center justify-between gap-3 rounded-[4px] px-3 py-3.5 transition-colors hover:bg-surface-muted"
                >
                  <div className="flex min-w-0 items-center gap-3">
                    <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-[5px] bg-surface-muted text-ink-secondary group-hover:bg-brand-subtle group-hover:text-brand">
                      <Warehouse className="h-4 w-4" strokeWidth={1.7} />
                    </div>
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <span className="text-[12.5px] font-medium text-ink">{wh.code}</span>
                        <span className="rounded-[3px] border border-border bg-surface-muted px-1.5 py-0.5 text-[10.5px] font-medium text-ink-secondary">
                          {isVi ? wh.branchVi : wh.branchEn}
                        </span>
                      </div>
                      <div className="truncate text-[12px] text-ink-secondary">
                        {isVi ? wh.nameVi : wh.nameEn}
                      </div>
                    </div>
                  </div>
                  <div className="flex items-center gap-2">
                    <span className={cn('h-2 w-2 rounded-full', wh.bar)} />
                    <ArrowUpRight className="h-3.5 w-3.5 text-ink-muted group-hover:text-brand" />
                  </div>
                </Link>
              ))}
            </div>
          </div>
        </div>
      </div>

      {/* Section 4: Actionable Alert Tables */}
      <div className="space-y-3">
        <h2 className="text-[12px] font-semibold uppercase tracking-wider text-ink-muted">
          {isVi ? 'Cảnh báo cần xử lý' : 'Actionable Alerts'}
        </h2>
        <div className="grid grid-cols-1 gap-4 xl:grid-cols-2">
          <div className="min-w-0 overflow-hidden rounded-[6px] border border-border bg-surface shadow-[0_1px_2px_rgba(15,23,42,0.03)]">
            <div className="flex items-center justify-between border-b border-border bg-surface-muted px-4 py-2.5">
              <span className="text-[11.5px] font-semibold uppercase tracking-wide text-ink-secondary">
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
                    <th className="px-4 py-2">{isVi ? 'Mã sản phẩm' : 'SKU'}</th>
                    <th className="px-4 py-2 text-right">{t.available}</th>
                    <th className="px-4 py-2 text-right">{t.min}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {(summary?.lowStockAlerts ?? []).length === 0 ? (
                    <tr><td colSpan={4} className="px-4 py-8 text-center text-ink-muted">{t.noLowStock}</td></tr>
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
            <div className="flex items-center justify-between border-b border-border bg-surface-muted px-4 py-2.5">
              <span className="text-[11.5px] font-semibold uppercase tracking-wide text-ink-secondary">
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
                    <tr><td colSpan={4} className="px-4 py-8 text-center text-ink-muted">{t.noOverdue}</td></tr>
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

      {/* Section 5: Quick Shortcut Strip */}
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
        {quickActions.map((qa) => {
          const Icon = qa.icon
          return (
            <Link
              key={qa.to}
              to={qa.to}
              className="group flex items-center justify-between gap-3 rounded-[6px] border border-border bg-surface px-4 py-3 shadow-[0_1px_2px_rgba(15,23,42,0.03)] transition-all hover:border-brand/40 hover:bg-brand-subtle/40"
            >
              <div className="flex min-w-0 items-center gap-2.5">
                <div className={cn('flex h-8 w-8 shrink-0 items-center justify-center rounded-[5px]', qa.color)}>
                  <Icon className="h-4 w-4" strokeWidth={1.85} />
                </div>
                <span className="truncate text-[13px] font-medium text-ink">{qa.label}</span>
              </div>
              <ArrowUpRight className="h-4 w-4 shrink-0 text-ink-muted transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5 group-hover:text-brand" />
            </Link>
          )
        })}
      </div>
    </div>
  )
}
