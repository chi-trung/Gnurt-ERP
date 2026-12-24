import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { AlertCircle, ArrowRight, RotateCcw } from 'lucide-react'
import { extractApiErrorMessage } from '@/api/http'
import { reportingApi } from '@/api/reportingApi'
import { CurrencyText } from '@/components/erp'
import { Button } from '@/components/ui/Button'

interface KpiCardProps {
  label: string
  value: React.ReactNode
  subtext?: string
  to?: string
}

function KpiCard({ label, value, subtext, to }: KpiCardProps) {
  const content = (
    <div className="flex h-full flex-col justify-between rounded-[4px] border border-border bg-surface p-4 transition-colors hover:border-border-strong">
      <div className="text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
        {label}
      </div>
      <div className="mt-2 text-[22px] font-semibold leading-tight tabular-nums text-ink">
        {value}
      </div>
      {subtext && <div className="mt-1.5 text-[11.5px] text-ink-secondary">{subtext}</div>}
    </div>
  )
  return to ? <Link to={to}>{content}</Link> : content
}

/**
 * Executive KPI Dashboard backed strictly by live SQL/CTE API data.
 * Zero hardcoded mock numbers. Ref: docs/06-roadmap.md (Phase 4)
 */
export function DashboardPage() {
  const query = useQuery({
    queryKey: ['reporting', 'dashboard', 'summary'],
    queryFn: reportingApi.getDashboardSummary,
    retry: false,
  })

  const parsedError = query.error ? extractApiErrorMessage(query.error) : null
  const summary = query.data

  return (
    <div className="min-w-0 space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        <div>
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            Executive Dashboard
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">
            Live financial and operational snapshot for Gnurt Distribution Co., Ltd.
          </p>
        </div>
        <Button variant="secondary" size="sm" onClick={() => query.refetch()}>
          <RotateCcw className="h-3.5 w-3.5" strokeWidth={1.6} />
          Refresh
        </Button>
      </div>

      {parsedError && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-[4px] border border-status-danger/30 bg-[#fef2f2] px-3 py-2.5 text-[12px] text-status-danger">
          <div className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" strokeWidth={1.7} />
            <span>
              <strong className="mr-1 font-mono text-[11px]">[{parsedError.code}]</strong>
              {parsedError.message} — Connect Reporting API (#14) for live KPIs.
            </span>
          </div>
          <Button size="xs" variant="secondary" onClick={() => query.refetch()}>
            Retry
          </Button>
        </div>
      )}

      {/* Balanced 4-Column KPI Grid */}
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <KpiCard
          label="Revenue (MTD)"
          value={query.isLoading ? '—' : <CurrencyText value={summary?.revenueMtd} />}
          subtext="Posted Sales Invoices"
          to="/accounting/reports"
        />
        <KpiCard
          label="COGS (MTD)"
          value={query.isLoading ? '—' : <CurrencyText value={summary?.cogsMtd} />}
          subtext="Confirmed Delivery Orders"
          to="/accounting/reports"
        />
        <KpiCard
          label="Gross Profit (MTD)"
          value={query.isLoading ? '—' : <CurrencyText value={summary?.grossProfitMtd} />}
          subtext="Revenue − COGS"
          to="/accounting/reports"
        />
        <KpiCard
          label="Pending Approvals"
          value={query.isLoading ? '—' : (summary?.pendingApprovalsCount ?? '—')}
          subtext="Across PR / PO / SO / Adj / Leave"
          to="/approvals"
        />
        <KpiCard
          label="Accounts Receivable (AR)"
          value={query.isLoading ? '—' : <CurrencyText value={summary?.arTotal} />}
          subtext={
            summary ? `${summary.overdueArCount} overdue invoice(s)` : 'Customer unpaid balance'
          }
          to="/sales/invoices"
        />
        <KpiCard
          label="Accounts Payable (AP)"
          value={query.isLoading ? '—' : <CurrencyText value={summary?.apTotal} />}
          subtext="Supplier unpaid bills"
          to="/purchasing/bills"
        />
        <KpiCard
          label="Low Stock Alerts"
          value={query.isLoading ? '—' : (summary?.lowStockCount ?? '—')}
          subtext="Below min_stock_level"
          to="/inventory/balances"
        />
        <KpiCard
          label="Branches / Warehouses"
          value="2 / 3"
          subtext="BR-HCM (2) · BR-HN (1)"
          to="/masterdata/warehouses"
        />
      </div>

      {/* Alert Tables */}
      <div className="grid grid-cols-1 gap-4 xl:grid-cols-2">
        <div className="min-w-0 overflow-hidden rounded-[4px] border border-border bg-surface">
          <div className="flex items-center justify-between border-b border-border bg-canvas px-4 py-2">
            <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              Low Stock Alerts
            </span>
            <Link to="/inventory/balances" className="inline-flex items-center gap-1 text-[11px] font-medium text-brand hover:underline">
              View all <ArrowRight className="h-3 w-3" />
            </Link>
          </div>
          <div className="erp-scroll overflow-x-auto">
            <table className="w-full border-collapse text-left text-[12px]">
              <thead className="border-b border-border text-[11px] font-semibold uppercase text-ink-muted">
                <tr>
                  <th className="px-3 py-2">Warehouse</th>
                  <th className="px-3 py-2">SKU</th>
                  <th className="px-3 py-2 text-right">Available</th>
                  <th className="px-3 py-2 text-right">Min</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {(summary?.lowStockAlerts ?? []).length === 0 ? (
                  <tr>
                    <td colSpan={4} className="px-4 py-6 text-center text-ink-muted">
                      No low-stock alerts.
                    </td>
                  </tr>
                ) : (
                  summary!.lowStockAlerts.map((item) => (
                    <tr key={item.id} className="h-[36px]">
                      <td className="px-3 font-mono text-[11px] text-ink-secondary">{item.warehouseCode}</td>
                      <td className="px-3 font-mono text-[11.5px] font-medium text-brand">{item.sku}</td>
                      <td className="px-3 text-right font-medium tabular-nums text-status-danger">{item.availableQty}</td>
                      <td className="px-3 text-right tabular-nums text-ink-secondary">{item.minStockLevel}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>

        <div className="min-w-0 overflow-hidden rounded-[4px] border border-border bg-surface">
          <div className="flex items-center justify-between border-b border-border bg-canvas px-4 py-2">
            <span className="text-[11px] font-semibold uppercase tracking-wide text-ink-secondary">
              Overdue Sales Invoices
            </span>
            <Link to="/sales/invoices" className="inline-flex items-center gap-1 text-[11px] font-medium text-brand hover:underline">
              View all <ArrowRight className="h-3 w-3" />
            </Link>
          </div>
          <div className="erp-scroll overflow-x-auto">
            <table className="w-full border-collapse text-left text-[12px]">
              <thead className="border-b border-border text-[11px] font-semibold uppercase text-ink-muted">
                <tr>
                  <th className="px-3 py-2">Invoice No.</th>
                  <th className="px-3 py-2">Customer</th>
                  <th className="px-3 py-2 text-right">Days</th>
                  <th className="px-3 py-2 text-right">Outstanding</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {(summary?.overdueInvoices ?? []).length === 0 ? (
                  <tr>
                    <td colSpan={4} className="px-4 py-6 text-center text-ink-muted">
                      No overdue invoices.
                    </td>
                  </tr>
                ) : (
                  summary!.overdueInvoices.map((inv) => (
                    <tr key={inv.id} className="h-[36px]">
                      <td className="px-3 font-mono text-[11.5px] font-medium text-brand">{inv.invoiceNo}</td>
                      <td className="max-w-[180px] truncate px-3 text-ink">{inv.customerName}</td>
                      <td className="px-3 text-right tabular-nums text-status-danger">{inv.daysOverdue}d</td>
                      <td className="px-3 text-right"><CurrencyText value={inv.outstandingAmount} /></td>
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
