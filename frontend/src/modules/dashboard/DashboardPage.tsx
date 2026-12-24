import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  Bar,
  BarChart,
  CartesianGrid,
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

  const p2pActive = hasLiveData ? (Number(summary?.apTotal ?? 0) > 0 ? 3 : 1) : 0
  const o2cActive = hasLiveData ? (Number(summary?.revenueMtd ?? 0) > 0 ? 3 : 1) : 0
  const glActive = hasLiveData ? (Number(summary?.grossProfitMtd ?? 0) !== 0 ? 3 : 0) : 0

  const chartData = hasLiveData
    ? [
        {
          name: isVi ? 'Tháng này' : 'MTD',
          revenue: Number(summary?.revenueMtd ?? 0),
          cogs: Number(summary?.cogsMtd ?? 0),
          profit: Number(summary?.grossProfitMtd ?? 0),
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
      {/* Compact Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3.5">
        <h1 className="text-[22px] font-semibold tracking-tight text-ink">
          {t.dashboardTitle}
        </h1>
        <Button variant="secondary" size="sm" onClick={() => query.refetch()}>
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
          {/* Revenue / COGS / Gross Profit Chart (2 cols) */}
          <div className="overflow-hidden rounded-[6px] border border-border bg-surface shadow-[0_1px_2px_rgba(15,23,42,0.03)] xl:col-span-2">
            <div className="flex items-center justify-between border-b border-border bg-surface-muted px-4 py-2.5">
              <span className="text-[11.5px] font-semibold uppercase tracking-wide text-ink-secondary">
                {isVi ? 'Doanh thu · Giá vốn · Lợi nhuận gộp' : 'Revenue · COGS · Gross Profit'}
              </span>
              <div className="flex items-center gap-3 text-[11px] text-ink-secondary">
                <span className="inline-flex items-center gap-1.5"><span className="h-2 w-2 rounded-[2px] bg-[#1d4e89]" />{isVi ? 'Doanh thu' : 'Revenue'}</span>
                <span className="inline-flex items-center gap-1.5"><span className="h-2 w-2 rounded-[2px] bg-[#64748b]" />{isVi ? 'Giá vốn' : 'COGS'}</span>
                <span className="inline-flex items-center gap-1.5"><span className="h-2 w-2 rounded-[2px] bg-[#15803d]" />{isVi ? 'Lãi gộp' : 'Profit'}</span>
              </div>
            </div>
            <div className="h-[260px] p-4">
              {chartData.length > 0 ? (
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={chartData} barGap={8}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" vertical={false} />
                    <XAxis dataKey="name" tick={{ fontSize: 12, fill: '#64748b' }} axisLine={false} tickLine={false} />
                    <YAxis tick={{ fontSize: 11, fill: '#64748b' }} axisLine={false} tickLine={false} />
                    <Tooltip />
                    <Bar dataKey="revenue" fill="#1d4e89" radius={[3, 3, 0, 0]} maxBarSize={42} />
                    <Bar dataKey="cogs" fill="#64748b" radius={[3, 3, 0, 0]} maxBarSize={42} />
                    <Bar dataKey="profit" fill="#15803d" radius={[3, 3, 0, 0]} maxBarSize={42} />
                  </BarChart>
                </ResponsiveContainer>
              ) : (
                <div className="flex h-full flex-col items-center justify-center rounded-[4px] border border-dashed border-border-strong bg-surface-muted/40 text-center">
                  <BarChart3 className="h-8 w-8 text-ink-muted/50" strokeWidth={1.5} />
                  <p className="mt-2 text-[12.5px] font-medium text-ink-secondary">
                    {isVi ? 'Biểu đồ tự hiển thị khi kết nối API #14' : 'Chart renders live once Reporting API #14 connects'}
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
                    <th className="px-4 py-2">SKU</th>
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
