import {
  ArrowLeftRight,
  BookOpen,
  Boxes,
  Building2,
  CalendarClock,
  ClipboardCheck,
  ClipboardList,
  CreditCard,
  Database,
  FileSpreadsheet,
  FileText,
  Landmark,
  LayoutDashboard,
  Package,
  PackageCheck,
  Receipt,
  RotateCcw,
  ShieldCheck,
  ShoppingCart,
  Store,
  Tag,
  Truck,
  Users,
  Wallet,
  Warehouse,
  type LucideIcon,
} from 'lucide-react'

export interface NavItem {
  label: string
  path: string
  icon: LucideIcon
  permission?: string
  badgeCount?: number
}

export interface NavGroup {
  title: string
  items: NavItem[]
}

export const NAV_GROUPS: NavGroup[] = [
  {
    title: 'Overview',
    items: [
      { label: 'Dashboard', path: '/dashboard', icon: LayoutDashboard, permission: 'reporting:dashboard:read' },
      { label: 'Approvals', path: '/approvals', icon: ClipboardCheck },
      { label: 'Traceability Graph', path: '/reporting/traceability', icon: ArrowLeftRight, permission: 'reporting:dashboard:read' },
    ],
  },
  {
    title: 'Purchasing (P2P)',
    items: [
      { label: 'Requisitions', path: '/purchasing/requisitions', icon: ClipboardList, permission: 'purchasing:pr:read' },
      { label: 'RFQs & Bids', path: '/purchasing/rfqs', icon: FileSpreadsheet, permission: 'purchasing:po:read' },
      { label: 'Purchase Orders', path: '/purchasing/orders', icon: ShoppingCart, permission: 'purchasing:po:read' },
      { label: 'Supplier Bills', path: '/purchasing/bills', icon: Receipt, permission: 'purchasing:bill:write' },
    ],
  },
  {
    title: 'Sales (O2C)',
    items: [
      { label: 'Quotations', path: '/sales/quotations', icon: FileText, permission: 'sales:quotation:write' },
      { label: 'B2B Price Lists', path: '/sales/price-lists', icon: Tag, permission: 'sales:order:read' },
      { label: 'Sales Orders', path: '/sales/orders', icon: Store, permission: 'sales:order:read' },
      { label: 'Delivery Orders', path: '/sales/deliveries', icon: Truck, permission: 'sales:order:read' },
      { label: 'Sales Invoices', path: '/sales/invoices', icon: Receipt, permission: 'sales:invoice:write' },
      { label: 'Sales Returns', path: '/sales/returns', icon: RotateCcw, permission: 'sales:return:write' },
    ],
  },
  {
    title: 'Inventory',
    items: [
      { label: 'Stock Balances', path: '/inventory/balances', icon: Boxes, permission: 'inventory:stock:read' },
      { label: 'Stock Ledger', path: '/inventory/ledger', icon: BookOpen, permission: 'inventory:stock:read' },
      { label: 'Goods Receipts', path: '/inventory/grns', icon: PackageCheck, permission: 'inventory:grn:write' },
      { label: 'Transfers', path: '/inventory/transfers', icon: ArrowLeftRight, permission: 'inventory:transfer:write' },
      { label: 'Adjustments', path: '/inventory/adjustments', icon: ClipboardList, permission: 'inventory:adjustment:write' },
      { label: 'Reorder Scanner', path: '/inventory/reorder', icon: Package, permission: 'inventory:stock:read' },
      { label: 'Serial & Warranty', path: '/inventory/serials', icon: ShieldCheck, permission: 'inventory:stock:read' },
    ],
  },
  {
    title: 'Accounting',
    items: [
      { label: 'Journal Entries', path: '/accounting/journals', icon: BookOpen, permission: 'accounting:journal:read' },
      { label: 'Payments & Receipts', path: '/accounting/payments', icon: CreditCard, permission: 'accounting:payment:write' },
      { label: 'Bank Reconciliation', path: '/accounting/bank-reconciliation', icon: Landmark, permission: 'accounting:payment:write' },
      { label: 'Department Budgets', path: '/accounting/budgets', icon: Wallet, permission: 'accounting:report:read' },
      { label: 'Fiscal Periods', path: '/accounting/periods', icon: CalendarClock, permission: 'accounting:period:manage' },
      { label: 'Financial Reports', path: '/accounting/reports', icon: FileSpreadsheet, permission: 'accounting:report:read' },
    ],
  },
  {
    title: 'HRM',
    items: [
      { label: 'Employees', path: '/hrm/employees', icon: Users, permission: 'hrm:employee:read' },
      { label: 'Attendance & Leave', path: '/hrm/attendance', icon: CalendarClock, permission: 'hrm:employee:read' },
      { label: 'Payroll Runs', path: '/hrm/payroll', icon: Wallet, permission: 'hrm:payroll:write' },
    ],
  },
  {
    title: 'Master Data',
    items: [
      { label: 'Products & SKUs', path: '/masterdata/products', icon: Package, permission: 'masterdata:product:read' },
      { label: 'Customers & Suppliers', path: '/masterdata/partners', icon: Building2, permission: 'masterdata:partner:read' },
      { label: 'Warehouses', path: '/masterdata/warehouses', icon: Warehouse, permission: 'masterdata:warehouse:manage' },
      { label: 'Categories & Taxes', path: '/masterdata/settings', icon: Tag, permission: 'masterdata:product:read' },
      { label: 'Chart of Accounts', path: '/masterdata/accounts', icon: Landmark, permission: 'masterdata:coa:manage' },
    ],
  },
  {
    title: 'Administration',
    items: [
      { label: 'Users', path: '/admin/users', icon: Users, permission: 'identity:user:manage' },
      { label: 'Roles & Permissions', path: '/admin/roles', icon: ShieldCheck, permission: 'identity:role:manage' },
      { label: 'Approval Rules', path: '/admin/approval-rules', icon: ClipboardCheck, permission: 'identity:role:manage' },
      { label: 'Audit Logs', path: '/admin/audit-logs', icon: Database, permission: 'identity:audit:read' },
    ],
  },
]
