import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  AlertTriangle,
  ArrowRight,
  BookOpen,
  Building2,
  CalendarClock,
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
    <div className="group relative flex h-full flex-col justify-between overflow-hidden rounded-[6px] border border-border bg-surface p-4 shadow-[0_1px_2px_rgba(15,23,42,0.04)] transition-all hover:border-border-strong hover:shadow-[0_4px_12px_rgba(15,23,42,0.06)]">
      <div className={cn('absolute inset-x-0 top-0 h-[3px]', accentBar)} />
      <div className="flex items-start justify-between gap-3">
        <div className="text-[11px] font-semibold uppercase tracking-wider text-ink-muted">
          {label}
        </div>
        <div className={cn('flex h-8 w-8 shrink-0 items-center justify-center rounded-[5px]', iconBg)}>
          <Icon className="h-4 w-4" strokeWidth={1.8} />
        </div>
      </div>
      <div className="mt-3 text-[23px] font-semibold leading-tight tracking-tight tabular-nums text-ink">
        {value}
      </div>
      {subtext && (
        <div className="mt-1.5 text-[12px] text-ink-secondary">{subtext}</div>
      )}
    </div>
  )
  return to ? <Link to={to}>{content}</Link> : content
}

interface WorkflowStep {
  num: string
  label: string
  desc: string
  icon: LucideIcon
  to: string
}

interface WorkflowLane {
  title: string
  subtitle: string
  badge: string
  headerIcon: LucideIcon
  accentBar: string
  iconBoxClass: string
  stepBadgeClass: string
  spineClass: string
  hoverRowClass: string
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

  const workflows: WorkflowLane[] = [
    {
      title: isVi ? 'Luồng mua hàng (P2P)' : 'Procure-to-Pay (P2P)',
      subtitle: isVi ? 'Từ đề xuất mua đến ghi nhận công nợ NCC' : 'From requisition to supplier payable',
      badge: isVi ? '4 bước' : '4 steps',
      headerIcon: ShoppingCart,
      accentBar: 'bg-[#1d4e89]',
      iconBoxClass: 'bg-[#eaf2fb] text-[#1d4e89]',
      stepBadgeClass: 'bg-[#eaf2fb] text-[#1d4e89] border-[#c8dcf3]',
      spineClass: 'bg-[#d4e3f5]',
      hoverRowClass: 'hover:bg-[#f4f8fd]',
      steps: [
        {
          num: '01',
          label: isVi ? 'Yêu cầu mua hàng (PR)' : 'Purchase Requisition',
          desc: isVi ? 'Đề xuất nhập thiết bị nội bộ' : 'Internal purchase request',
          icon: ClipboardList,
          to: '/purchasing/requisitions',
        },
        {
          num: '02',
          label: isVi ? 'Đơn mua hàng (PO)' : 'Purchase Order',
          desc: isVi ? 'Phê duyệt đơn gửi nhà cung cấp' : 'Approved supplier order',
          icon: ShoppingCart,
          to: '/purchasing/orders',
        },
        {
          num: '03',
          label: isVi ? 'Phiếu nhập kho (GRN)' : 'Goods Receipt Note',
          desc: isVi ? 'Tăng tồn kho & tính lại giá vốn MAC' : 'Update stock & MAC cost',
          icon: PackageCheck,
          to: '/inventory/grns',
        },
        {
          num: '04',
          label: isVi ? 'Hóa đơn NCC (AP)' : 'Supplier Bill',
          desc: isVi ? 'Ghi nhận VAT đầu vào & phải trả' : 'Clear GRNI & book payable',
          icon: Receipt,
          to: '/purchasing/bills',
        },
      ],
    },
    {
      title: isVi ? 'Luồng bán hàng (O2C)' : 'Order-to-Cash (O2C)',
      subtitle: isVi ? 'Từ báo giá đến giao hàng & ghi nhận doanh thu' : 'From quote to delivery & revenue',
      badge: isVi ? '4 bước' : '4 steps',
      headerIcon: Store,
      accentBar: 'bg-[#15803d]',
      iconBoxClass: 'bg-[#eaf6ef] text-[#15803d]',
      stepBadgeClass: 'bg-[#eaf6ef] text-[#15803d] border-[#bfe3cd]',
      spineClass: 'bg-[#cce8d7]',
      hoverRowClass: 'hover:bg-[#f3faf6]',
      steps: [
        {
          num: '01',
          label: isVi ? 'Báo giá khách hàng (QT)' : 'Sales Quotation',
          desc: isVi ? 'Gửi báo giá B2B cho đối tác' : 'Send formal price offer',
          icon: FileText,
          to: '/sales/quotations',
        },
        {
          num: '02',
          label: isVi ? 'Đơn bán hàng (SO)' : 'Sales Order',
          desc: isVi ? 'Kiểm tra hạn mức nợ & giữ chỗ kho' : 'Credit check & stock reserve',
          icon: Store,
          to: '/sales/orders',
        },
        {
          num: '03',
          label: isVi ? 'Phiếu xuất kho (DO)' : 'Delivery Order',
          desc: isVi ? 'Trừ tồn kho & hạch toán giá vốn' : 'Issue stock & post COGS',
          icon: Truck,
          to: '/sales/deliveries',
        },
        {
          num: '04',
          label: isVi ? 'Hóa đơn bán hàng (AR)' : 'Sales Invoice',
          desc: isVi ? 'Ghi nhận doanh thu, VAT & phải thu' : 'Post revenue, VAT & AR',
          icon: Receipt,
          to: '/sales/invoices',
        },
      ],
    },
    {
      title: isVi ? 'Kế toán & Sổ cái (GL)' : 'Accounting & Reports',
      subtitle: isVi ? 'Đối chiếu thu chi, bút toán kép & khóa kỳ' : 'Settlement, ledger & period close',
      badge: isVi ? '4 bước' : '4 steps',
      headerIcon: BookOpen,
      accentBar: 'bg-[#0f766e]',
      iconBoxClass: 'bg-[#e8f5f3] text-[#0f766e]',
      stepBadgeClass: 'bg-[#e8f5f3] text-[#0f766e] border-[#bde2dc]',
      spineClass: 'bg-[#c9e5e0]',
      hoverRowClass: 'hover:bg-[#f2faf8]',
      steps: [
        {
          num: '01',
          label: isVi ? 'Thu / Chi công nợ' : 'Payments & Receipts',
          desc: isVi ? 'Phân bổ thu AR & chi trả AP' : 'Allocate AR/AP settlements',
          icon: CreditCard,
          to: '/accounting/payments',
        },
        {
          num: '02',
          label: isVi ? 'Bút toán kép (Nợ/Có)' : 'Journal Entries',
          desc: isVi ? 'Sổ cái bất biến, cân bằng tự động' : 'Balanced immutable postings',
          icon: BookOpen,
          to: '/accounting/journals',
        },
        {
          num: '03',
          label: isVi ? 'Quản lý & Khóa kỳ' : 'Fiscal Periods',
          desc: isVi ? 'Chặn hạch toán lùi vào kỳ đã đóng' : 'Lock closed accounting months',
          icon: CalendarClock,
          to: '/accounting/periods',
        },
        {
          num: '04',
          label: isVi ? 'Báo cáo tài chính' : 'Financial Reports',
          desc: isVi ? 'Cân đối thử, Lãi/Lỗ (P&L), Tuổi nợ' : 'Trial balance, P&L & aging',
          icon: FileSpreadsheet,
          to: '/accounting/reports',
        },
      ],
    },
  ]

  return (
    <div className="min-w-0 space-y-5">
      {/* Page Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3.5">
        <div>
          <h1 className="text-[22px] font-semibold tracking-tight text-ink">
            {t.dashboardTitle}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">{t.dashboardSub}</p>
        </div>
        <Button variant="secondary" size="sm" onClick={() => query.refetch()}>
          <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.7} />
          {t.refresh}
        </Button>
      </div>

      {/* Calm Offline Notice */}
      {query.error && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-[6px] border border-[#c8dcf3] bg-[#f4f8fd] px-4 py-2.5 text-[12.5px] text-ink-secondary">
          <div className="flex items-center gap-2.5">
            <Info className="h-4 w-4 shrink-0 text-[#1d4e89]" strokeWidth={1.8} />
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

      {/* Balanced 4-Column KPI Grid */}
      <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-2 lg:grid-cols-4">
        <KpiCard
          label={t.kpiRevenue}
          value={query.isLoading ? '—' : <CurrencyText value={summary?.revenueMtd} />}
          subtext={t.kpiRevenueSub}
          icon={TrendingUp}
          accentBar="bg-[#1d4e89]"
          iconBg="bg-[#eaf2fb] text-[#1d4e89]"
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
          accentBar="bg-[#15803d]"
          iconBg="bg-[#eaf6ef] text-[#15803d]"
          to="/accounting/reports"
        />
        <KpiCard
          label={t.kpiPending}
          value={query.isLoading ? '—' : (summary?.pendingApprovalsCount ?? '—')}
          subtext={t.kpiPendingSub}
          icon={ClipboardCheck}
          accentBar="bg-[#1d4ed8]"
          iconBg="bg-[#eef3fd] text-[#1d4ed8]"
          to="/approvals"
        />
        <KpiCard
          label={t.kpiAr}
          value={query.isLoading ? '—' : <CurrencyText value={summary?.arTotal} />}
          subtext={
            summary
              ? `${summary.overdueArCount} ${isVi ? 'hóa đơn quá hạn' : 'overdue'}`
              : t.kpiArSub
          }
          icon={CreditCard}
          accentBar="bg-[#0f766e]"
          iconBg="bg-[#e8f5f3] text-[#0f766e]"
          to="/sales/invoices"
        />
        <KpiCard
          label={t.kpiAp}
          value={query.isLoading ? '—' : <CurrencyText value={summary?.apTotal} />}
          subtext={t.kpiApSub}
          icon={AlertTriangle}
          accentBar="bg-[#b45309]"
          iconBg="bg-[#fbf4ea] text-[#b45309]"
          to="/purchasing/bills"
        />
        <KpiCard
          label={t.kpiLowStock}
          value={query.isLoading ? '—' : (summary?.lowStockCount ?? '—')}
          subtext={t.kpiLowStockSub}
          icon={PackageMinus}
          accentBar="bg-[#b91c1c]"
          iconBg="bg-[#fbf0f0] text-[#b91c1c]"
          to="/inventory/balances"
        />
        <KpiCard
          label={t.kpiBranches}
          value="2 / 3"
          subtext={t.kpiBranchesSub}
          icon={Building2}
          accentBar="bg-[#2563eb]"
          iconBg="bg-[#eff5ff] text-[#2563eb]"
          to="/masterdata/warehouses"
        />
      </div>

      {/* Symmetrical 3-Lane Connected Pipeline Cards (NEVER wraps awkwardly!) */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        {workflows.map((lane) => {
          const HeaderIcon = lane.headerIcon
          return (
            <section
              key={lane.title}
              className="relative flex flex-col overflow-hidden rounded-[6px] border border-border bg-surface shadow-[0_1px_2px_rgba(15,23,42,0.04)]"
            >
              {/* Top Accent Bar */}
              <div className={cn('h-[3px] w-full', lane.accentBar)} />

              {/* Lane Header */}
              <div className="flex items-start justify-between gap-3 border-b border-border px-4 py-3.5">
                <div className="flex min-w-0 items-center gap-3">
                  <div
                    className={cn(
                      'flex h-9 w-9 shrink-0 items-center justify-center rounded-[5px]',
                      lane.iconBoxClass,
                    )}
                  >
                    <HeaderIcon className="h-[18px] w-[18px]" strokeWidth={1.8} />
                  </div>
                  <div className="min-w-0">
                    <h2 className="truncate text-[13.5px] font-semibold text-ink">
                      {lane.title}
                    </h2>
                    <p className="truncate text-[11.5px] text-ink-muted">
                      {lane.subtitle}
                    </p>
                  </div>
                </div>
                <span className="shrink-0 rounded-[3px] border border-border bg-surface-muted px-1.5 py-0.5 font-mono text-[10.5px] font-medium text-ink-secondary">
                  {lane.badge}
                </span>
              </div>

              {/* Vertical Connected Steps — Always Balanced & Aligned */}
              <div className="flex-1 p-2">
                {lane.steps.map((step, idx) => {
                  const StepIcon = step.icon
                  const isLast = idx === lane.steps.length - 1
                  return (
                    <Link
                      key={step.to}
                      to={step.to}
                      className={cn(
                        'group relative flex items-center gap-3 rounded-[5px] px-2.5 py-2.5 transition-colors',
                        lane.hoverRowClass,
                      )}
                    >
                      {/* Number Badge + Vertical Connector Spine */}
                      <div className="relative flex w-8 shrink-0 flex-col items-center">
                        <span
                          className={cn(
                            'relative z-10 flex h-7 w-7 items-center justify-center rounded-[4px] border font-mono text-[11px] font-semibold tabular-nums',
                            lane.stepBadgeClass,
                          )}
                        >
                          {step.num}
                        </span>
                        {!isLast && (
                          <span
                            className={cn(
                              'absolute top-7 h-[22px] w-[2px]',
                              lane.spineClass,
                            )}
                          />
                        )}
                      </div>

                      {/* Label & Helper */}
                      <div className="min-w-0 flex-1">
                        <div className="flex items-center gap-1.5">
                          <StepIcon
                            className="h-3.5 w-3.5 shrink-0 text-ink-muted transition-colors group-hover:text-ink"
                            strokeWidth={1.7}
                          />
                          <span className="truncate text-[13px] font-medium text-ink">
                            {step.label}
                          </span>
                        </div>
                        <div className="mt-0.5 truncate pl-5 text-[11.5px] text-ink-muted">
                          {step.desc}
                        </div>
                      </div>

                      <ChevronRight
                        className="h-4 w-4 shrink-0 text-ink-muted/60 transition-transform group-hover:translate-x-0.5 group-hover:text-ink"
                        strokeWidth={1.8}
                      />
                    </Link>
                  )
                })}
              </div>
            </section>
          )
        })}
      </div>

      {/* Alert Tables */}
      <div className="grid grid-cols-1 gap-4 xl:grid-cols-2">
        <div className="min-w-0 overflow-hidden rounded-[6px] border border-border bg-surface shadow-[0_1px_2px_rgba(15,23,42,0.04)]">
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

        <div className="min-w-0 overflow-hidden rounded-[6px] border border-border bg-surface shadow-[0_1px_2px_rgba(15,23,42,0.04)]">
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
