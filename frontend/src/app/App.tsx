import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { MainErpLayout } from '@/layouts/MainErpLayout'
import { PlaceholderPage } from '@/pages/PlaceholderPage'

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
          <Route element={<MainErpLayout />}>
            <Route index element={<Navigate to="/dashboard" replace />} />
            <Route
              path="/dashboard"
              element={
                <PlaceholderPage
                  title="Executive Dashboard"
                  description="Real-time Revenue, COGS, Gross Profit, AR/AP aging, and low-stock KPIs."
                  issueRef="Issue #14"
                />
              }
            />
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
            <Route
              path="/admin/*"
              element={
                <PlaceholderPage
                  title="Administration"
                  description="Users, Roles & Permissions matrix, and immutable Audit Logs."
                  issueRef="Issue #6"
                />
              }
            />
            <Route path="*" element={<Navigate to="/dashboard" replace />} />
          </Route>
        </Routes>
      </BrowserRouter>
    </QueryClientProvider>
  )
}
