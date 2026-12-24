import { http } from './http'
import type { ApiResponse, PageResponse } from './types'

export interface PurchaseRequisitionDto {
  id: string
  prNo: string
  branchCode: string
  requesterName: string
  requestDate: string
  neededDate: string
  totalEstimatedAmount: string | number
  status: string
}

export interface PurchaseOrderLineDto {
  id?: string
  productId: string
  sku?: string
  productName?: string
  uomCode?: string
  orderedQty: number
  receivedQty?: number
  unitPrice: number
  discountRate: number
  taxRate: number
  lineTotal?: number
}

export interface PurchaseOrderDto {
  id: string
  poNo: string
  supplierId: string
  supplierName: string
  warehouseId: string
  warehouseCode: string
  orderDate: string
  expectedDate: string
  status: string
  subtotal: string | number
  discountAmount: string | number
  taxAmount: string | number
  totalAmount: string | number
  notes?: string
  lines?: PurchaseOrderLineDto[]
  version: number
}

export interface SupplierBillDto {
  id: string
  billNo: string
  supplierInvoiceRef?: string
  supplierName: string
  poNo?: string
  billDate: string
  dueDate: string
  totalAmount: string | number
  paidAmount: string | number
  status: string
}

export interface DocListParams {
  page: number
  size: number
  search?: string
  status?: string
}

export const purchasingApi = {
  async listRequisitions(params: DocListParams): Promise<PageResponse<PurchaseRequisitionDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<PurchaseRequisitionDto>>>(
      '/purchasing/requisitions',
      { params },
    )
    return data.data
  },

  async listOrders(params: DocListParams): Promise<PageResponse<PurchaseOrderDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<PurchaseOrderDto>>>(
      '/purchasing/orders',
      { params },
    )
    return data.data
  },

  async getOrder(id: string): Promise<PurchaseOrderDto> {
    const { data } = await http.get<ApiResponse<PurchaseOrderDto>>(`/purchasing/orders/${id}`)
    return data.data
  },

  async approveOrder(id: string, reason?: string): Promise<PurchaseOrderDto> {
    const { data } = await http.post<ApiResponse<PurchaseOrderDto>>(
      `/purchasing/orders/${id}/approve`,
      { reason },
    )
    return data.data
  },

  async rejectOrder(id: string, reason: string): Promise<PurchaseOrderDto> {
    const { data } = await http.post<ApiResponse<PurchaseOrderDto>>(
      `/purchasing/orders/${id}/reject`,
      { reason },
    )
    return data.data
  },

  async cancelOrder(id: string, reason: string): Promise<PurchaseOrderDto> {
    const { data } = await http.post<ApiResponse<PurchaseOrderDto>>(
      `/purchasing/orders/${id}/cancel`,
      { reason },
    )
    return data.data
  },

  async submitOrder(id: string): Promise<PurchaseOrderDto> {
    const { data } = await http.post<ApiResponse<PurchaseOrderDto>>(
      `/purchasing/orders/${id}/submit`,
    )
    return data.data
  },

  async listBills(params: DocListParams): Promise<PageResponse<SupplierBillDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<SupplierBillDto>>>(
      '/purchasing/bills',
      { params },
    )
    return data.data
  },

  async postBill(id: string): Promise<SupplierBillDto> {
    const { data } = await http.post<ApiResponse<SupplierBillDto>>(
      `/purchasing/bills/${id}/post`,
    )
    return data.data
  },
}
