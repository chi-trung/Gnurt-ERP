import { http } from './http'
import type { ApiResponse, PageResponse } from './types'

export interface QuotationDto {
  id: string
  qtNo: string
  customerName: string
  quoteDate: string
  validUntil: string
  totalAmount: string | number
  status: string
}

export interface SalesOrderDto {
  id: string
  soNo: string
  customerName: string
  warehouseCode: string
  orderDate: string
  totalAmount: string | number
  status: string
}

export interface DeliveryOrderDto {
  id: string
  doNo: string
  soNo: string
  customerName: string
  warehouseCode: string
  deliveryDate: string
  status: string
}

export interface SalesInvoiceDto {
  id: string
  invoiceNo: string
  customerName: string
  soNo?: string
  dueDate: string
  totalAmount: string | number
  paidAmount: string | number
  status: string
}

export interface SalesReturnDto {
  id: string
  returnNo: string
  doNo: string
  customerName: string
  returnDate: string
  reason: string
  status: string
}

export interface QuotationLineRequest {
  productId: string
  qty: number
  unitPrice: number
  discountRate?: number
  taxRate?: number
}

export interface SaveQuotationRequest {
  customerId: string
  quoteDate: string
  validUntil?: string
  notes?: string
  lines: QuotationLineRequest[]
}

export interface SalesOrderLineRequest {
  productId: string
  orderedQty: number
  unitPrice: number
  discountRate?: number
  taxRate?: number
}

export interface SaveSalesOrderRequest {
  customerId: string
  warehouseId: string
  orderDate: string
  expectedDeliveryDate?: string
  notes?: string
  lines: SalesOrderLineRequest[]
  version?: number
}

export interface SalesListParams {
  page: number
  size: number
  search?: string
  status?: string
}

export const salesApi = {
  async listQuotations(params: SalesListParams): Promise<PageResponse<QuotationDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<QuotationDto>>>('/sales/quotations', { params })
    return data.data
  },

  async createQuotation(payload: SaveQuotationRequest): Promise<QuotationDto> {
    const { data } = await http.post<ApiResponse<QuotationDto>>('/sales/quotations', payload)
    return data.data
  },

  async listOrders(params: SalesListParams): Promise<PageResponse<SalesOrderDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<SalesOrderDto>>>('/sales/orders', { params })
    return data.data
  },

  async createOrder(payload: SaveSalesOrderRequest): Promise<SalesOrderDto> {
    const { data } = await http.post<ApiResponse<SalesOrderDto>>('/sales/orders', payload)
    return data.data
  },

  async approveOrder(id: string, reason?: string): Promise<SalesOrderDto> {
    const { data } = await http.post<ApiResponse<SalesOrderDto>>(`/sales/orders/${id}/approve`, { reason })
    return data.data
  },

  async rejectOrder(id: string, reason: string): Promise<SalesOrderDto> {
    const { data } = await http.post<ApiResponse<SalesOrderDto>>(`/sales/orders/${id}/reject`, { reason })
    return data.data
  },

  async cancelOrder(id: string, reason: string): Promise<SalesOrderDto> {
    const { data } = await http.post<ApiResponse<SalesOrderDto>>(`/sales/orders/${id}/cancel`, { reason })
    return data.data
  },

  async listDeliveries(params: SalesListParams): Promise<PageResponse<DeliveryOrderDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<DeliveryOrderDto>>>('/inventory/dos', { params })
    return data.data
  },

  async confirmDelivery(id: string): Promise<DeliveryOrderDto> {
    const { data } = await http.post<ApiResponse<DeliveryOrderDto>>(`/inventory/dos/${id}/confirm`)
    return data.data
  },

  async listInvoices(params: SalesListParams): Promise<PageResponse<SalesInvoiceDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<SalesInvoiceDto>>>('/sales/invoices', { params })
    return data.data
  },

  async postInvoice(id: string): Promise<SalesInvoiceDto> {
    const { data } = await http.post<ApiResponse<SalesInvoiceDto>>(`/sales/invoices/${id}/post`)
    return data.data
  },

  async listReturns(params: SalesListParams): Promise<PageResponse<SalesReturnDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<SalesReturnDto>>>('/sales/returns', { params })
    return data.data
  },

  async receiveReturn(id: string): Promise<SalesReturnDto> {
    const { data } = await http.post<ApiResponse<SalesReturnDto>>(`/sales/returns/${id}/receive`)
    return data.data
  },
}
