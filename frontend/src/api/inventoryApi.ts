import { http } from './http'
import type { ApiResponse, PageResponse } from './types'

export interface StockBalanceDto {
  id: string
  warehouseCode: string
  sku: string
  productName: string
  uomCode: string
  onHandQty: string | number
  reservedQty: string | number
  availableQty: string | number
  movingAvgCost?: string | number
  minStockLevel: string | number
  isLowStock: boolean
}

export interface StockLedgerDto {
  id: string
  movementDate: string
  warehouseCode: string
  sku: string
  productName: string
  movementType: string
  qtyDelta: string | number
  unitCost?: string | number
  balanceAfter: string | number
  avgCostAfter?: string | number
  referenceNo: string
}

export interface GrnLineRequest {
  poLineId: string
  receivedQty: number
}

export interface SaveGrnRequest {
  poId: string
  receiptDate: string
  notes?: string
  lines: GrnLineRequest[]
}

export interface GrnDto {
  id: string
  grnNo: string
  poId?: string
  poNo: string
  supplierId?: string
  supplierName: string
  warehouseId?: string
  warehouseCode: string
  receiptDate: string
  status: string
  notes?: string
  version?: number
}

export interface TransferLineRequest {
  productId: string
  qty: number
}

export interface SaveTransferRequest {
  fromWarehouseId: string
  toWarehouseId: string
  transferDate: string
  notes?: string
  lines: TransferLineRequest[]
}

export interface StockTransferDto {
  id: string
  transferNo: string
  fromWarehouseId?: string
  fromWarehouseCode: string
  toWarehouseId?: string
  toWarehouseCode: string
  transferDate: string
  status: string
  notes?: string
  version?: number
}

export interface AdjustmentLineRequest {
  productId: string
  countedQty: number
}

export interface SaveAdjustmentRequest {
  warehouseId: string
  adjustmentDate: string
  reason: string
  lines: AdjustmentLineRequest[]
}

export interface StockAdjustmentDto {
  id: string
  adjustmentNo: string
  warehouseId?: string
  warehouseCode: string
  adjustmentDate: string
  reason: string
  status: string
  version?: number
}

export interface InventoryListParams {
  page: number
  size: number
  search?: string
  warehouseId?: string
  lowStockOnly?: boolean
  movementType?: string
}

export const inventoryApi = {
  async listBalances(params: InventoryListParams): Promise<PageResponse<StockBalanceDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<StockBalanceDto>>>(
      '/inventory/balances',
      { params },
    )
    return data.data
  },

  async listLedger(params: InventoryListParams): Promise<PageResponse<StockLedgerDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<StockLedgerDto>>>(
      '/inventory/ledger',
      { params },
    )
    return data.data
  },

  async listGrns(params: InventoryListParams): Promise<PageResponse<GrnDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<GrnDto>>>('/inventory/grns', { params })
    return data.data
  },

  async createGrn(payload: SaveGrnRequest): Promise<GrnDto> {
    const { data } = await http.post<ApiResponse<GrnDto>>('/inventory/grns', payload)
    return data.data
  },

  async confirmGrn(id: string): Promise<GrnDto> {
    const { data } = await http.post<ApiResponse<GrnDto>>(`/inventory/grns/${id}/confirm`)
    return data.data
  },

  async listTransfers(params: InventoryListParams): Promise<PageResponse<StockTransferDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<StockTransferDto>>>(
      '/inventory/transfers',
      { params },
    )
    return data.data
  },

  async createTransfer(payload: SaveTransferRequest): Promise<StockTransferDto> {
    const { data } = await http.post<ApiResponse<StockTransferDto>>(
      '/inventory/transfers',
      payload,
    )
    return data.data
  },

  async completeTransfer(id: string): Promise<StockTransferDto> {
    const { data } = await http.post<ApiResponse<StockTransferDto>>(
      `/inventory/transfers/${id}/complete`,
    )
    return data.data
  },

  async listAdjustments(params: InventoryListParams): Promise<PageResponse<StockAdjustmentDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<StockAdjustmentDto>>>(
      '/inventory/adjustments',
      { params },
    )
    return data.data
  },

  async createAdjustment(payload: SaveAdjustmentRequest): Promise<StockAdjustmentDto> {
    const { data } = await http.post<ApiResponse<StockAdjustmentDto>>(
      '/inventory/adjustments',
      payload,
    )
    return data.data
  },

  async approveAdjustment(id: string, reason?: string): Promise<StockAdjustmentDto> {
    const { data } = await http.post<ApiResponse<StockAdjustmentDto>>(
      `/inventory/adjustments/${id}/approve`,
      { reason },
    )
    return data.data
  },

  async rejectAdjustment(id: string, reason: string): Promise<StockAdjustmentDto> {
    const { data } = await http.post<ApiResponse<StockAdjustmentDto>>(
      `/inventory/adjustments/${id}/reject`,
      { reason },
    )
    return data.data
  },
}
