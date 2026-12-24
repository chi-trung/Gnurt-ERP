import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { MainErpLayout } from '@/layouts/MainErpLayout'
import { AuditLogsPage } from '@/modules/admin/AuditLogsPage'
import { RolesPage } from '@/modules/admin/RolesPage'
import { UsersPage } from '@/modules/admin/UsersPage'
import { LoginPage } from '@/modules/auth/LoginPage'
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
            <Route
              path="/purchasing/*"
              element={
                <PlaceholderPage
                  title="Purchasing (Procure-to-Pay)"
                  description="Purchase Requisitions, Purchase Orders, and Supplier Bills."
                  issueRef="Issue #9"
                />
              }
            />
            <Route
              path="/sales/*"
              element={
                <PlaceholderPage
                  title="Sales (Order-to-Cash)"
                  description="Quotations, Sales Orders, Delivery Orders, Invoices, and Sales Returns."
                  issueRef="Issue #13"
                />
              }
            />
            <Route
              path="/inventory/*"
              element={
                <PlaceholderPage
                  title="Inventory Management"
                  description="Stock Balances, immutable Stock Ledger, GRNs, Transfers, and Adjustments."
                  issueRef="Issue #26"
                />
              }
            />
            <Route
              path="/accounting/*"
              element={
                <PlaceholderPage
                  title="Accounting & General Ledger"
                  description="Journal Entries, Payments & Receipts, Fiscal Periods, and Financial Reports."
                  issueRef="Issue #31"
                />
              }
            />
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
            <Route
              path="/masterdata/*"
              element={
                <PlaceholderPage
                  title="Master Data"
                  description="Products, Customers, Suppliers, Warehouses, Categories, Taxes, and Chart of Accounts."
                  issueRef="Issue #23"
                />
              }
            />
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
