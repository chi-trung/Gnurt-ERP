import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { MainErpLayout } from '@/layouts/MainErpLayout'
import { FinancialReportsPage } from '@/modules/accounting/FinancialReportsPage'
import { FiscalPeriodsPage } from '@/modules/accounting/FiscalPeriodsPage'
import { JournalEntriesPage } from '@/modules/accounting/JournalEntriesPage'
import { PaymentsPage } from '@/modules/accounting/PaymentsPage'
import { AuditLogsPage } from '@/modules/admin/AuditLogsPage'
import { RolesPage } from '@/modules/admin/RolesPage'
import { UsersPage } from '@/modules/admin/UsersPage'
import { LoginPage } from '@/modules/auth/LoginPage'
import { AdjustmentsPage } from '@/modules/inventory/AdjustmentsPage'
import { GrnsPage } from '@/modules/inventory/GrnsPage'
import { StockBalancesPage } from '@/modules/inventory/StockBalancesPage'
import { StockLedgerPage } from '@/modules/inventory/StockLedgerPage'
import { TransfersPage } from '@/modules/inventory/TransfersPage'
import { AccountsPage } from '@/modules/masterdata/AccountsPage'
import { PartnersPage } from '@/modules/masterdata/PartnersPage'
import { ProductsPage } from '@/modules/masterdata/ProductsPage'
import { SettingsPage } from '@/modules/masterdata/SettingsPage'
import { WarehousesPage } from '@/modules/masterdata/WarehousesPage'
import { PurchaseOrderFormPage } from '@/modules/purchasing/PurchaseOrderFormPage'
import { PurchaseOrdersPage } from '@/modules/purchasing/PurchaseOrdersPage'
import { RequisitionsPage } from '@/modules/purchasing/RequisitionsPage'
import { SupplierBillsPage } from '@/modules/purchasing/SupplierBillsPage'
import { DeliveryOrdersPage } from '@/modules/sales/DeliveryOrdersPage'
import { QuotationsPage } from '@/modules/sales/QuotationsPage'
import { SalesInvoicesPage } from '@/modules/sales/SalesInvoicesPage'
import { SalesOrdersPage } from '@/modules/sales/SalesOrdersPage'
import { SalesReturnsPage } from '@/modules/sales/SalesReturnsPage'
import { PlaceholderPage } from '@/pages/PlaceholderPage'
import { PrimitivesPreviewPage } from '@/pages/PrimitivesPreviewPage'

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
})

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route element={<MainErpLayout />}>
            <Route index element={<Navigate to="/dashboard" replace />} />
            <Route path="/dashboard" element={<PrimitivesPreviewPage />} />
            <Route
              path="/approvals"
              element={
                <PlaceholderPage
                  title="Approvals Inbox"
                  description="Unified queue for pending PR, PO, SO, Stock Adjustments, Returns, and Leave Requests."
                  issueRef="Issue #32"
                />
              }
            />
            <Route path="/purchasing/requisitions" element={<RequisitionsPage />} />
            <Route path="/purchasing/orders" element={<PurchaseOrdersPage />} />
            <Route path="/purchasing/orders/:id" element={<PurchaseOrderFormPage />} />
            <Route path="/purchasing/bills" element={<SupplierBillsPage />} />
            <Route path="/purchasing/*" element={<Navigate to="/purchasing/orders" replace />} />
            <Route path="/sales/quotations" element={<QuotationsPage />} />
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
            <Route path="/inventory/*" element={<Navigate to="/inventory/balances" replace />} />
            <Route path="/accounting/journals" element={<JournalEntriesPage />} />
            <Route path="/accounting/payments" element={<PaymentsPage />} />
            <Route path="/accounting/periods" element={<FiscalPeriodsPage />} />
            <Route path="/accounting/reports" element={<FinancialReportsPage />} />
            <Route path="/accounting/*" element={<Navigate to="/accounting/journals" replace />} />
            <Route
              path="/hrm/*"
              element={
                <PlaceholderPage
                  title="Human Resources & Payroll"
                  description="Employees, Attendance, Leave Requests, and Monthly Payroll Runs."
                  issueRef="Issue #16"
                />
              }
            />
            <Route path="/masterdata/products" element={<ProductsPage />} />
            <Route path="/masterdata/partners" element={<PartnersPage />} />
            <Route path="/masterdata/warehouses" element={<WarehousesPage />} />
            <Route path="/masterdata/settings" element={<SettingsPage />} />
            <Route path="/masterdata/accounts" element={<AccountsPage />} />
            <Route path="/masterdata/*" element={<Navigate to="/masterdata/products" replace />} />
            <Route path="/admin/users" element={<UsersPage />} />
            <Route path="/admin/roles" element={<RolesPage />} />
            <Route path="/admin/audit-logs" element={<AuditLogsPage />} />
            <Route path="/admin/*" element={<Navigate to="/admin/users" replace />} />
            <Route path="*" element={<Navigate to="/dashboard" replace />} />
          </Route>
        </Routes>
      </BrowserRouter>
    </QueryClientProvider>
  )
}
