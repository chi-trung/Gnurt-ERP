import { lazy, Suspense } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { ToastHost } from '@/components/erp/ToastHost'
import { MainErpLayout } from '@/layouts/MainErpLayout'
import { LoginPage } from '@/modules/auth/LoginPage'
import { useAuthStore } from '@/stores/authStore'

const DashboardPage = lazy(() => import('@/modules/dashboard/DashboardPage').then((m) => ({ default: m.DashboardPage })))
const ApprovalsInboxPage = lazy(() => import('@/modules/approvals/ApprovalsInboxPage').then((m) => ({ default: m.ApprovalsInboxPage })))

const RequisitionsPage = lazy(() => import('@/modules/purchasing/RequisitionsPage').then((m) => ({ default: m.RequisitionsPage })))
const PurchaseOrdersPage = lazy(() => import('@/modules/purchasing/PurchaseOrdersPage').then((m) => ({ default: m.PurchaseOrdersPage })))
const PurchaseOrderFormPage = lazy(() => import('@/modules/purchasing/PurchaseOrderFormPage').then((m) => ({ default: m.PurchaseOrderFormPage })))
const SupplierBillsPage = lazy(() => import('@/modules/purchasing/SupplierBillsPage').then((m) => ({ default: m.SupplierBillsPage })))
const RfqsPage = lazy(() => import('@/modules/purchasing/RfqsPage').then((m) => ({ default: m.RfqsPage })))

const QuotationsPage = lazy(() => import('@/modules/sales/QuotationsPage').then((m) => ({ default: m.QuotationsPage })))
const SalesOrdersPage = lazy(() => import('@/modules/sales/SalesOrdersPage').then((m) => ({ default: m.SalesOrdersPage })))
const DeliveryOrdersPage = lazy(() => import('@/modules/sales/DeliveryOrdersPage').then((m) => ({ default: m.DeliveryOrdersPage })))
const SalesInvoicesPage = lazy(() => import('@/modules/sales/SalesInvoicesPage').then((m) => ({ default: m.SalesInvoicesPage })))
const SalesReturnsPage = lazy(() => import('@/modules/sales/SalesReturnsPage').then((m) => ({ default: m.SalesReturnsPage })))
const PriceListsPage = lazy(() => import('@/modules/sales/PriceListsPage').then((m) => ({ default: m.PriceListsPage })))

const StockBalancesPage = lazy(() => import('@/modules/inventory/StockBalancesPage').then((m) => ({ default: m.StockBalancesPage })))
const StockLedgerPage = lazy(() => import('@/modules/inventory/StockLedgerPage').then((m) => ({ default: m.StockLedgerPage })))
const GrnsPage = lazy(() => import('@/modules/inventory/GrnsPage').then((m) => ({ default: m.GrnsPage })))
const TransfersPage = lazy(() => import('@/modules/inventory/TransfersPage').then((m) => ({ default: m.TransfersPage })))
const AdjustmentsPage = lazy(() => import('@/modules/inventory/AdjustmentsPage').then((m) => ({ default: m.AdjustmentsPage })))
const ReorderSuggestionsPage = lazy(() => import('@/modules/inventory/ReorderSuggestionsPage').then((m) => ({ default: m.ReorderSuggestionsPage })))
const SerialWarrantyPage = lazy(() => import('@/modules/inventory/SerialWarrantyPage').then((m) => ({ default: m.SerialWarrantyPage })))

const JournalEntriesPage = lazy(() => import('@/modules/accounting/JournalEntriesPage').then((m) => ({ default: m.JournalEntriesPage })))
const PaymentsPage = lazy(() => import('@/modules/accounting/PaymentsPage').then((m) => ({ default: m.PaymentsPage })))
const FiscalPeriodsPage = lazy(() => import('@/modules/accounting/FiscalPeriodsPage').then((m) => ({ default: m.FiscalPeriodsPage })))
const FinancialReportsPage = lazy(() => import('@/modules/accounting/FinancialReportsPage').then((m) => ({ default: m.FinancialReportsPage })))
const BankReconciliationPage = lazy(() => import('@/modules/accounting/BankReconciliationPage').then((m) => ({ default: m.BankReconciliationPage })))
const BudgetsPage = lazy(() => import('@/modules/accounting/BudgetsPage').then((m) => ({ default: m.BudgetsPage })))

const TraceabilityPage = lazy(() => import('@/modules/reporting/TraceabilityPage').then((m) => ({ default: m.TraceabilityPage })))

const EmployeesPage = lazy(() => import('@/modules/hrm/EmployeesPage').then((m) => ({ default: m.EmployeesPage })))
const AttendanceLeavePage = lazy(() => import('@/modules/hrm/AttendanceLeavePage').then((m) => ({ default: m.AttendanceLeavePage })))
const PayrollRunsPage = lazy(() => import('@/modules/hrm/PayrollRunsPage').then((m) => ({ default: m.PayrollRunsPage })))

const ProductsPage = lazy(() => import('@/modules/masterdata/ProductsPage').then((m) => ({ default: m.ProductsPage })))
const PartnersPage = lazy(() => import('@/modules/masterdata/PartnersPage').then((m) => ({ default: m.PartnersPage })))
const WarehousesPage = lazy(() => import('@/modules/masterdata/WarehousesPage').then((m) => ({ default: m.WarehousesPage })))
const SettingsPage = lazy(() => import('@/modules/masterdata/SettingsPage').then((m) => ({ default: m.SettingsPage })))
const AccountsPage = lazy(() => import('@/modules/masterdata/AccountsPage').then((m) => ({ default: m.AccountsPage })))

const UsersPage = lazy(() => import('@/modules/admin/UsersPage').then((m) => ({ default: m.UsersPage })))
const RolesPage = lazy(() => import('@/modules/admin/RolesPage').then((m) => ({ default: m.RolesPage })))
const ApprovalRulesPage = lazy(() => import('@/modules/admin/ApprovalRulesPage').then((m) => ({ default: m.ApprovalRulesPage })))
const AuditLogsPage = lazy(() => import('@/modules/admin/AuditLogsPage').then((m) => ({ default: m.AuditLogsPage })))

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
})

function RequireAuth({ children }: { children: React.ReactElement }) {
  const accessToken = useAuthStore((s) => s.accessToken)
  const location = useLocation()
  if (!accessToken) {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  }
  return children
}

function RouteFallback() {
  return (
    <div className="space-y-3 py-2">
      <div className="h-6 w-48 animate-pulse rounded-[3px] bg-surface-muted" />
      <div className="h-4 w-72 animate-pulse rounded-[3px] bg-surface-muted" />
      <div className="h-64 w-full animate-pulse rounded-[5px] border border-border bg-surface" />
    </div>
  )
}

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <Suspense fallback={<RouteFallback />}>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route
              element={
                <RequireAuth>
                  <MainErpLayout />
                </RequireAuth>
              }
            >
              <Route index element={<Navigate to="/dashboard" replace />} />
              <Route path="/dashboard" element={<DashboardPage />} />
              <Route path="/approvals" element={<ApprovalsInboxPage />} />
              <Route path="/reporting/traceability" element={<TraceabilityPage />} />

              <Route path="/purchasing/requisitions" element={<RequisitionsPage />} />
              <Route path="/purchasing/rfqs" element={<RfqsPage />} />
              <Route path="/purchasing/orders" element={<PurchaseOrdersPage />} />
              <Route path="/purchasing/orders/:id" element={<PurchaseOrderFormPage />} />
              <Route path="/purchasing/bills" element={<SupplierBillsPage />} />
              <Route path="/purchasing/*" element={<Navigate to="/purchasing/orders" replace />} />

              <Route path="/sales/quotations" element={<QuotationsPage />} />
              <Route path="/sales/price-lists" element={<PriceListsPage />} />
              <Route path="/sales/orders" element={<SalesOrdersPage />} />
              <Route path="/sales/deliveries" element={<DeliveryOrdersPage />} />
              <Route path="/sales/invoices" element={<SalesInvoicesPage />} />
              <Route path="/sales/returns" element={<SalesReturnsPage />} />
              <Route path="/sales/*" element={<Navigate to="/sales/orders" replace />} />

              <Route path="/inventory/balances" element={<StockBalancesPage />} />
              <Route path="/inventory/ledger" element={<StockLedgerPage />} />
              <Route path="/inventory/grns" element={<GrnsPage />} />
              <Route path="/inventory/transfers" element={<TransfersPage />} />
              <Route path="/inventory/adjustments" element={<AdjustmentsPage />} />
              <Route path="/inventory/reorder" element={<ReorderSuggestionsPage />} />
              <Route path="/inventory/serials" element={<SerialWarrantyPage />} />
              <Route path="/inventory/*" element={<Navigate to="/inventory/balances" replace />} />

              <Route path="/accounting/journals" element={<JournalEntriesPage />} />
              <Route path="/accounting/payments" element={<PaymentsPage />} />
              <Route path="/accounting/bank-reconciliation" element={<BankReconciliationPage />} />
              <Route path="/accounting/budgets" element={<BudgetsPage />} />
              <Route path="/accounting/periods" element={<FiscalPeriodsPage />} />
              <Route path="/accounting/reports" element={<FinancialReportsPage />} />
              <Route path="/accounting/*" element={<Navigate to="/accounting/journals" replace />} />

              <Route path="/hrm/employees" element={<EmployeesPage />} />
              <Route path="/hrm/attendance" element={<AttendanceLeavePage />} />
              <Route path="/hrm/payroll" element={<PayrollRunsPage />} />
              <Route path="/hrm/*" element={<Navigate to="/hrm/employees" replace />} />

              <Route path="/masterdata/products" element={<ProductsPage />} />
              <Route path="/masterdata/partners" element={<PartnersPage />} />
              <Route path="/masterdata/warehouses" element={<WarehousesPage />} />
              <Route path="/masterdata/settings" element={<SettingsPage />} />
              <Route path="/masterdata/accounts" element={<AccountsPage />} />
              <Route path="/masterdata/*" element={<Navigate to="/masterdata/products" replace />} />

              <Route path="/admin/users" element={<UsersPage />} />
              <Route path="/admin/roles" element={<RolesPage />} />
              <Route path="/admin/approval-rules" element={<ApprovalRulesPage />} />
              <Route path="/admin/audit-logs" element={<AuditLogsPage />} />
              <Route path="/admin/*" element={<Navigate to="/admin/users" replace />} />

              <Route path="*" element={<Navigate to="/dashboard" replace />} />
            </Route>
          </Routes>
        </Suspense>
      </BrowserRouter>
      <ToastHost />
    </QueryClientProvider>
  )
}
