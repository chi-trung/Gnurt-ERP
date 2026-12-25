import { http } from './http'
import type { ApiResponse, PageResponse } from './types'

export interface DepartmentRefDto {
  id: string
  branchId: string
  branchCode: string
  branchName: string
  code: string
  name: string
  managerId?: string
  isActive: boolean
}

export interface PurchaseRequisitionLineDto {
  id: string
  productId: string
  sku?: string
  productName?: string
  qty: number
  estimatedPrice: number
  notes?: string
}

export interface PurchaseRequisitionDto {
  id: string
  prNo: string
  branchId?: string
  branchCode: string
  requesterId?: string
  requesterName: string
  requestDate: string
  neededDate: string
  totalEstimatedAmount: string | number
  status: string
  notes?: string
  version?: number
  lines?: PurchaseRequisitionLineDto[]
}

export interface RequisitionLineRequest {
  productId: string
  qty: number
  estimatedPrice?: number
  notes?: string
}

export interface SaveRequisitionRequest {
  branchId?: string
  requestDate: string
  neededDate?: string
  notes?: string
  lines: RequisitionLineRequest[]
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

export interface PoLineRequest {
  productId: string
  orderedQty: number
  unitPrice: number
  discountRate?: number
  taxRate?: number
}

export interface SavePurchaseOrderRequest {
  prId?: string
  supplierId: string
  warehouseId: string
  orderDate: string
  expectedDate?: string
  notes?: string
  lines: PoLineRequest[]
  version?: number
}

export interface PurchaseOrderDto {
  id: string
  poNo: string
  prId?: string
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

export interface BillLineRequest {
  productId?: string
  description: string
  qty: number
  unitPrice: number
  taxRate?: number
}

export interface SaveBillRequest {
  supplierInvoiceRef?: string
  supplierId: string
  poId?: string
  grnId?: string
  billDate: string
  dueDate: string
  lines: BillLineRequest[]
  version?: number
}

export interface SupplierBillDto {
  id: string
  billNo: string
  supplierInvoiceRef?: string
  supplierId?: string
  supplierName: string
  poId?: string
  poNo?: string
  grnId?: string
  billDate: string
  dueDate: string
  subtotal?: string | number
  taxAmount?: string | number
  totalAmount: string | number
  paidAmount: string | number
  status: string
  version?: number
}

export interface DocListParams {
  page: number
  size: number
  search?: string
  status?: string
}

export interface ThreeWayMatchLineDto {
  lineNo: number
  productId: string
  sku: string
  productName: string
  poQty: string | number
  poUnitPrice: string | number
  grnReceivedQty: string | number
  previouslyBilledQty: string | number
  billQty: string | number
  billUnitPrice: string | number
  qtyVariance: string | number
  priceVariancePct: string | number
  lineStatus: string
}

export interface ThreeWayMatchDto {
  billId: string
  billNo: string
  poNo?: string | null
  tolerancePct: string | number
  overallStatus: string
  lines: ThreeWayMatchLineDto[]
}

export const purchasingApi = {
  async listDepartments(): Promise<DepartmentRefDto[]> {
    const { data } = await http.get<ApiResponse<DepartmentRefDto[]>>('/masterdata/departments')
    return data.data
  },

  async listRequisitions(params: DocListParams): Promise<PageResponse<PurchaseRequisitionDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<PurchaseRequisitionDto>>>(
      '/purchasing/requisitions',
      { params },
    )
    return data.data
  },

  async createRequisition(payload: SaveRequisitionRequest): Promise<PurchaseRequisitionDto> {
    const { data } = await http.post<ApiResponse<PurchaseRequisitionDto>>(
      '/purchasing/requisitions',
      payload,
    )
    return data.data
  },

  async approveRequisition(id: string): Promise<PurchaseRequisitionDto> {
    const { data } = await http.post<ApiResponse<PurchaseRequisitionDto>>(
      `/purchasing/requisitions/${id}/approve`,
    )
    return data.data
  },

  async rejectRequisition(id: string, reason: string): Promise<PurchaseRequisitionDto> {
    const { data } = await http.post<ApiResponse<PurchaseRequisitionDto>>(
      `/purchasing/requisitions/${id}/reject`,
      { reason },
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

  async createOrder(payload: SavePurchaseOrderRequest): Promise<PurchaseOrderDto> {
    const { data } = await http.post<ApiResponse<PurchaseOrderDto>>(
      '/purchasing/orders',
      payload,
    )
    return data.data
  },

  async updateOrder(id: string, payload: SavePurchaseOrderRequest): Promise<PurchaseOrderDto> {
    const { data } = await http.put<ApiResponse<PurchaseOrderDto>>(
      `/purchasing/orders/${id}`,
      payload,
    )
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

  async createBill(payload: SaveBillRequest): Promise<SupplierBillDto> {
    const { data } = await http.post<ApiResponse<SupplierBillDto>>(
      '/purchasing/bills',
      payload,
    )
    return data.data
  },

  async postBill(
    id: string,
    payload?: { overrideMismatch?: boolean; overrideReason?: string },
  ): Promise<SupplierBillDto> {
    const { data } = await http.post<ApiResponse<SupplierBillDto>>(
      `/purchasing/bills/${id}/post`,
      payload ?? {},
    )
    return data.data
  },

  async getThreeWayMatch(id: string): Promise<ThreeWayMatchDto> {
    const { data } = await http.get<ApiResponse<ThreeWayMatchDto>>(
      `/purchasing/bills/${id}/three-way-match`,
    )
    return data.data
  },
}
