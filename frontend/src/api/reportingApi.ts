import { http } from './http'
import type { ApiResponse } from './types'

export interface LowStockAlertDto {
  id: string
  warehouseCode: string
  sku: string
  productName: string
  availableQty: string | number
  minStockLevel: string | number
}

export interface OverdueInvoiceDto {
  id: string
  invoiceNo: string
  customerName: string
  dueDate: string
  outstandingAmount: string | number
  daysOverdue: number
}

export interface DashboardSummaryDto {
  revenueMtd: string | number
  cogsMtd: string | number
  grossProfitMtd: string | number
  arTotal: string | number
  apTotal: string | number
  overdueArCount: number
  lowStockCount: number
  pendingApprovalsCount: number
  lowStockAlerts: LowStockAlertDto[]
  overdueInvoices: OverdueInvoiceDto[]
}

export interface DashboardTrendPointDto {
  month: string
  revenue: string | number
  cogs: string | number
  grossProfit: string | number
  invoiceCount?: number
}

export interface ApprovalItemDto {
  id: string
  docType: 'PR' | 'PO' | 'SO' | 'STOCK_ADJUSTMENT' | 'SALES_RETURN' | 'LEAVE_REQUEST'
  docNo: string
  requesterOrPartner: string
  submittedDate: string
  amount?: string | number | null
  status: string
}

export const reportingApi = {
  async getDashboardSummary(branchCode?: string): Promise<DashboardSummaryDto> {
    const params = branchCode && branchCode !== 'ALL' ? { branchCode } : undefined
    const { data } = await http.get<ApiResponse<DashboardSummaryDto>>(
      '/reporting/dashboard/summary',
      { params },
    )
    return data.data
  },

  async getDashboardTrend(months = 6, branchCode?: string): Promise<DashboardTrendPointDto[]> {
    const params: Record<string, string | number> = { months }
    if (branchCode && branchCode !== 'ALL') {
      params.branchCode = branchCode
    }
    const { data } = await http.get<ApiResponse<DashboardTrendPointDto[]>>(
      '/reporting/dashboard/trend',
      { params },
    )
    return data.data
  },

  async listPendingApprovals(): Promise<ApprovalItemDto[]> {
    const { data } = await http.get<ApiResponse<ApprovalItemDto[]>>(
      '/reporting/approvals/pending',
    )
    return data.data
  },

  async processApproval(
    item: ApprovalItemDto,
    mode: 'approve' | 'reject',
    reason?: string,
  ): Promise<void> {
    const routeMap: Record<ApprovalItemDto['docType'], string> = {
      PR: `/purchasing/requisitions/${item.id}/${mode}`,
      PO: `/purchasing/orders/${item.id}/${mode}`,
      SO: `/sales/orders/${item.id}/${mode}`,
      STOCK_ADJUSTMENT: `/inventory/adjustments/${item.id}/${mode}`,
      SALES_RETURN: `/sales/returns/${item.id}/${mode}`,
      LEAVE_REQUEST: `/hrm/leave-requests/${item.id}/${mode}`,
    }
    await http.post(routeMap[item.docType], { reason })
  },
}
