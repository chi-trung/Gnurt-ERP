import type { Locale } from '@/stores/localeStore'

const MODULE_VI: Record<string, string> = {
  accounting: 'Kế toán',
  hrm: 'Nhân sự',
  identity: 'Quản trị & Bảo mật',
  inventory: 'Kho vận',
  masterdata: 'Danh mục gốc',
  purchasing: 'Mua hàng',
  reporting: 'Báo cáo',
  sales: 'Bán hàng',
}

const ROLE_NAME_VI: Record<string, string> = {
  ADMIN: 'Quản trị hệ thống',
  DIRECTOR: 'Giám đốc / Người duyệt',
  ACCOUNTANT: 'Kế toán',
  PURCHASING: 'Nhân viên mua hàng',
  SALES: 'Nhân viên kinh doanh',
  WAREHOUSE: 'Thủ kho',
  HR: 'Quản lý nhân sự',
  'System Administrator': 'Quản trị hệ thống',
  'Director / Approver': 'Giám đốc / Người duyệt',
  Accountant: 'Kế toán',
  'Purchasing Officer': 'Nhân viên mua hàng',
  'Sales Executive': 'Nhân viên kinh doanh',
  'Warehouse Keeper': 'Thủ kho',
  'HR Manager': 'Quản lý nhân sự',
}

const ROLE_DESC_VI: Record<string, string> = {
  ADMIN: 'Toàn quyền hệ thống, quản lý người dùng, vai trò, cấu hình và nhật ký.',
  DIRECTOR: 'Xem toàn bộ báo cáo, bảng điều khiển và phê duyệt chứng từ.',
  ACCOUNTANT: 'Ghi sổ hóa đơn, lập phiếu thu chi, quản lý bút toán và báo cáo tài chính.',
  PURCHASING: 'Quản lý nhà cung cấp, lập yêu cầu mua, đơn đặt mua và hóa đơn đầu vào.',
  SALES: 'Quản lý khách hàng, báo giá và đơn đặt bán hàng.',
  WAREHOUSE: 'Xác nhận phiếu nhập, phiếu xuất, chuyển kho và kiểm kê tồn kho.',
  HR: 'Quản lý nhân viên, chấm công, duyệt nghỉ phép và chạy bảng lương.',
}

const PERMISSION_DESC_VI: Record<string, string> = {
  'accounting:journal:post': 'Ghi sổ bút toán kế toán',
  'accounting:journal:read': 'Xem bút toán kế toán',
  'accounting:journal:write': 'Lập bút toán thủ công',
  'accounting:payment:write': 'Lập phiếu thu phải thu và phiếu chi phải trả',
  'accounting:period:manage': 'Đóng và mở lại kỳ kế toán',
  'accounting:report:read': 'Xem báo cáo tài chính',
  'hrm:employee:read': 'Xem hồ sơ nhân viên',
  'hrm:employee:write': 'Thêm mới và cập nhật nhân viên',
  'hrm:leave:approve': 'Phê duyệt đơn nghỉ phép',
  'hrm:payroll:approve': 'Phê duyệt và ghi sổ bảng lương',
  'hrm:payroll:write': 'Lập và tính bảng lương',
  'identity:audit:read': 'Xem nhật ký hệ thống',
  'identity:role:manage': 'Quản lý vai trò và phân quyền',
  'identity:user:manage': 'Quản lý tài khoản người dùng',
  'inventory:adjustment:approve': 'Phê duyệt phiếu điều chỉnh tồn kho',
  'inventory:adjustment:write': 'Lập và gửi phiếu điều chỉnh tồn kho',
  'inventory:cost:read': 'Xem giá vốn và giá vốn bình quân',
  'inventory:do:confirm': 'Xác nhận phiếu xuất kho',
  'inventory:do:write': 'Lập và cập nhật phiếu xuất kho',
  'inventory:grn:confirm': 'Xác nhận phiếu nhập kho',
  'inventory:grn:write': 'Lập và cập nhật phiếu nhập kho',
  'inventory:stock:read': 'Xem tồn kho và thẻ kho',
  'inventory:transfer:write': 'Lập và hoàn tất chuyển kho nội bộ',
  'masterdata:coa:manage': 'Quản lý hệ thống tài khoản kế toán',
  'masterdata:partner:read': 'Xem danh sách khách hàng và nhà cung cấp',
  'masterdata:partner:write': 'Thêm mới và cập nhật khách hàng, nhà cung cấp',
  'masterdata:product:read': 'Xem danh mục sản phẩm',
  'masterdata:product:write': 'Thêm mới và cập nhật sản phẩm',
  'masterdata:warehouse:manage': 'Quản lý danh mục kho hàng',
  'purchasing:bill:post': 'Ghi sổ hóa đơn nhà cung cấp',
  'purchasing:bill:write': 'Lập và cập nhật hóa đơn nhà cung cấp',
  'purchasing:po:approve': 'Phê duyệt hoặc từ chối đơn đặt mua hàng',
  'purchasing:po:read': 'Xem đơn đặt mua hàng',
  'purchasing:po:write': 'Lập và cập nhật đơn đặt mua hàng',
  'purchasing:pr:approve': 'Phê duyệt hoặc từ chối yêu cầu mua hàng',
  'purchasing:pr:read': 'Xem yêu cầu mua hàng',
  'purchasing:pr:write': 'Lập và cập nhật yêu cầu mua hàng',
  'reporting:dashboard:read': 'Xem bảng điều khiển điều hành',
  'reporting:export:execute': 'Xuất báo cáo Excel và PDF',
  'sales:invoice:post': 'Ghi sổ hóa đơn bán hàng',
  'sales:invoice:write': 'Lập và cập nhật hóa đơn bán hàng',
  'sales:order:approve': 'Phê duyệt hoặc từ chối đơn đặt bán hàng',
  'sales:order:read': 'Xem đơn đặt bán hàng',
  'sales:order:write': 'Lập và cập nhật đơn đặt bán hàng',
  'sales:quotation:write': 'Lập và cập nhật báo giá khách hàng',
  'sales:return:approve': 'Phê duyệt phiếu trả hàng',
  'sales:return:write': 'Lập và cập nhật phiếu trả hàng',
}

const ACCOUNT_NAME_VI: Record<string, string> = {
  '1010': 'Tiền mặt tại quỹ',
  '1020': 'Tiền gửi ngân hàng',
  '1100': 'Phải thu khách hàng',
  '1200': 'Hàng tồn kho',
  '1310': 'Thuế GTGT đầu vào được khấu trừ',
  '2010': 'Phải trả nhà cung cấp',
  '2020': 'Hàng đã nhập chờ hóa đơn',
  '2110': 'Thuế GTGT đầu ra phải nộp',
  '2210': 'Phải trả người lao động',
  '2220': 'Phải trả bảo hiểm và thuế thu nhập cá nhân',
  '3010': 'Vốn chủ sở hữu',
  '3020': 'Lợi nhuận chưa phân phối',
  '4010': 'Doanh thu bán hàng',
  '4020': 'Hàng bán bị trả lại và giảm giá',
  '5010': 'Giá vốn hàng bán',
  '5020': 'Chi phí hao hụt điều chỉnh kho',
  '5030': 'Thu nhập thừa điều chỉnh kho',
  '5110': 'Chi phí lương và phụ cấp',
  '5190': 'Chi phí quản lý hoạt động chung',
  'Cash on Hand': 'Tiền mặt tại quỹ',
  'Bank Account': 'Tiền gửi ngân hàng',
  'Accounts Receivable (AR)': 'Phải thu khách hàng',
  Inventory: 'Hàng tồn kho',
  'Input VAT Receivable': 'Thuế GTGT đầu vào được khấu trừ',
  'Accounts Payable (AP)': 'Phải trả nhà cung cấp',
  'GRNI Clearing': 'Hàng đã nhập chờ hóa đơn',
  'Output VAT Payable': 'Thuế GTGT đầu ra phải nộp',
  'Salaries Payable': 'Phải trả người lao động',
  'Insurance & PIT Payable': 'Phải trả bảo hiểm và thuế thu nhập cá nhân',
  "Owner's Equity": 'Vốn chủ sở hữu',
  'Retained Earnings': 'Lợi nhuận chưa phân phối',
  'Sales Revenue': 'Doanh thu bán hàng',
  'Sales Returns & Allowances': 'Hàng bán bị trả lại và giảm giá',
  'Cost of Goods Sold (COGS)': 'Giá vốn hàng bán',
  'Inventory Adjustment Loss': 'Chi phí hao hụt điều chỉnh kho',
  'Inventory Adjustment Gain': 'Thu nhập thừa điều chỉnh kho',
  'Salaries & Wages Expense': 'Chi phí lương và phụ cấp',
  'General Operating Expense': 'Chi phí quản lý hoạt động chung',
}

const WAREHOUSE_NAME_VI: Record<string, string> = {
  'WH-HCM-01': 'Kho tổng Tân Bình',
  'WH-HCM-02': 'Kho phụ Quận 7',
  'WH-HN-01': 'Kho Cầu Giấy',
  'Tan Binh Main Warehouse': 'Kho tổng Tân Bình',
  'District 7 Secondary Warehouse': 'Kho phụ Quận 7',
  'Cau Giay Warehouse': 'Kho Cầu Giấy',
}

const CATEGORY_NAME_VI: Record<string, string> = {
  'IT Accessories': 'Phụ kiện công nghệ',
  'Laptops & Computers': 'Máy tính xách tay và máy bàn',
  'Monitors & Displays': 'Màn hình hiển thị',
  'Office Equipment': 'Thiết bị văn phòng',
}

const BRANCH_NAME_VI: Record<string, string> = {
  'BR-HCM': 'Chi nhánh TP. Hồ Chí Minh',
  'BR-HN': 'Chi nhánh Hà Nội',
  'Ho Chi Minh Branch': 'Chi nhánh TP. Hồ Chí Minh',
  'Hanoi Branch': 'Chi nhánh Hà Nội',
}

const POSITION_VI: Record<string, string> = {
  'Sales Executive': 'Nhân viên kinh doanh',
  'Warehouse Keeper': 'Thủ kho',
  Accountant: 'Kế toán',
  'Purchasing Officer': 'Nhân viên mua hàng',
  'HR Manager': 'Quản lý nhân sự',
  'IT Support': 'Hỗ trợ kỹ thuật',
  Director: 'Giám đốc',
}

const AUDIT_ACTION_VI: Record<string, string> = {
  LOGIN: 'Đăng nhập',
  LOGOUT: 'Đăng xuất',
  LOGIN_FAILED: 'Đăng nhập thất bại',
  CREATE: 'Tạo mới',
  UPDATE: 'Cập nhật',
  DELETE: 'Xóa',
  SUBMIT: 'Gửi duyệt',
  APPROVE: 'Phê duyệt',
  REJECT: 'Từ chối',
  CANCEL: 'Hủy bỏ',
  CONFIRM: 'Xác nhận',
  POST: 'Ghi sổ',
  REVERSE: 'Đảo bút toán',
  CLOSE: 'Đóng kỳ',
  REOPEN: 'Mở lại kỳ',
  COMPLETE: 'Hoàn tất',
  PAY: 'Thanh toán',
  RECEIVE: 'Nhập kho',
  ACTIVATE: 'Kích hoạt',
  DEACTIVATE: 'Ngừng hoạt động',
  ROLE_PERMISSIONS_UPDATED: 'Cập nhật phân quyền',
  PASSWORD_RESET: 'Đặt lại mật khẩu',
}

const ENTITY_TYPE_VI: Record<string, string> = {
  USER: 'Người dùng',
  ROLE: 'Vai trò',
  PRODUCT: 'Sản phẩm',
  CUSTOMER: 'Khách hàng',
  SUPPLIER: 'Nhà cung cấp',
  WAREHOUSE: 'Kho hàng',
  CATEGORY: 'Danh mục',
  TAX: 'Thuế suất',
  ACCOUNT: 'Tài khoản kế toán',
  PURCHASE_REQUISITION: 'Yêu cầu mua hàng',
  PURCHASE_ORDER: 'Đơn đặt mua hàng',
  GOODS_RECEIPT_NOTE: 'Phiếu nhập kho',
  SUPPLIER_BILL: 'Hóa đơn nhà cung cấp',
  QUOTATION: 'Báo giá',
  SALES_ORDER: 'Đơn đặt bán hàng',
  DELIVERY_ORDER: 'Phiếu xuất kho',
  SALES_INVOICE: 'Hóa đơn bán hàng',
  SALES_RETURN: 'Phiếu trả hàng',
  STOCK_TRANSFER: 'Phiếu chuyển kho',
  STOCK_ADJUSTMENT: 'Phiếu điều chỉnh kho',
  JOURNAL_ENTRY: 'Bút toán',
  PAYMENT: 'Phiếu thu / chi',
  FISCAL_PERIOD: 'Kỳ kế toán',
  EMPLOYEE: 'Nhân viên',
  LEAVE_REQUEST: 'Đơn nghỉ phép',
  PAYROLL_RUN: 'Bảng lương',
}

export function translateModule(mod: string, locale: Locale): string {
  if (locale === 'en') return mod
  return MODULE_VI[mod.toLowerCase()] ?? mod
}

export function translateRoleName(code: string | null | undefined, fallback: string, locale: Locale): string {
  if (locale === 'en') return fallback
  return (code && ROLE_NAME_VI[code]) || ROLE_NAME_VI[fallback] || fallback
}

export function translateRoleDesc(code: string | null | undefined, fallback: string, locale: Locale): string {
  if (locale === 'en') return fallback
  return (code && ROLE_DESC_VI[code]) || fallback
}

export function translatePermissionDesc(code: string, fallback: string, locale: Locale): string {
  if (locale === 'en') return fallback
  return PERMISSION_DESC_VI[code] ?? fallback
}

export function translateAccountName(code: string | null | undefined, fallback: string, locale: Locale): string {
  if (locale === 'en') return fallback
  return (code && ACCOUNT_NAME_VI[code]) || ACCOUNT_NAME_VI[fallback] || fallback
}

export function translateWarehouseName(code: string | null | undefined, fallback: string, locale: Locale): string {
  if (locale === 'en') return fallback
  return (code && WAREHOUSE_NAME_VI[code]) || WAREHOUSE_NAME_VI[fallback] || fallback
}

export function translateCategoryName(name: string | null | undefined, locale: Locale): string {
  if (!name) return '—'
  if (locale === 'en') return name
  return CATEGORY_NAME_VI[name] ?? name
}

export function translateBranchName(code: string | null | undefined, fallback: string, locale: Locale): string {
  if (locale === 'en') return fallback
  return (code && BRANCH_NAME_VI[code]) || BRANCH_NAME_VI[fallback] || fallback
}

export function translatePosition(title: string | null | undefined, locale: Locale): string {
  if (!title) return '—'
  if (locale === 'en') return title
  return POSITION_VI[title] ?? title
}

export function translateAuditAction(action: string | null | undefined, locale: Locale): string {
  if (!action) return '—'
  if (locale === 'en') return action
  return AUDIT_ACTION_VI[action.toUpperCase()] ?? action.replace(/_/g, ' ')
}

export function translateEntityType(entity: string | null | undefined, locale: Locale): string {
  if (!entity) return '—'
  if (locale === 'en') return entity
  return ENTITY_TYPE_VI[entity.toUpperCase()] ?? entity.replace(/_/g, ' ')
}
