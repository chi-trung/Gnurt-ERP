import axios from 'axios'
import { extractApiErrorMessage, http } from './http'
import type { ApiErrorResponse, ApiResponse, PageResponse } from './types'

function toPageResponse<T>(
  payload: PageResponse<T> | T[],
  fallbackPage = 0,
  fallbackSize = 20,
): PageResponse<T> {
  if (Array.isArray(payload)) {
    return {
      items: payload,
      page: fallbackPage,
      size: fallbackSize,
      totalElements: payload.length,
      totalPages: Math.max(1, Math.ceil(payload.length / Math.max(fallbackSize, 1))),
    }
  }
  return payload
}

/**
 * Returns true when an API endpoint is not deployed yet or unreachable
 * (network error, gateway error, or generic HTTP 404/405/501 without a domain error body).
 */
export function isEndpointUnavailable(error: unknown): boolean {
  if (!error) return false
  if (axios.isAxiosError<ApiErrorResponse>(error)) {
    const status = error.response?.status
    if (!error.response || status === 405 || status === 501 || status === 502 || status === 503) {
      return true
    }
    if (status === 404) {
      const domainCode = error.response.data?.error?.code
      if (!domainCode || domainCode === 'NOT_FOUND' || domainCode === 'ENDPOINT_NOT_FOUND') {
        return true
      }
      return false
    }
    return false
  }
  return extractApiErrorMessage(error).code === 'NETWORK_ERROR'
}

/* ============================================================================
 * #102 — RFQ & Supplier Bid Comparison Matrix (/purchasing/rfqs)
 * ============================================================================ */

export type RfqStatus = 'DRAFT' | 'OPEN' | 'AWARDED' | 'CANCELLED'
export type RfqBidStatus = 'SUBMITTED' | 'AWARDED' | 'REJECTED'

export interface RfqLineDto {
  id: string
  productId: string
  sku?: string
  productName?: string
  qty: number | string
  uomCode?: string
  notes?: string
}

export interface RfqBidLineDto {
  id?: string
  rfqLineId: string
  unitPrice: number | string
  taxRate: number | string
  lineTotal: number | string
  isLowestPrice?: boolean
}

export interface RfqBidDto {
  id: string
  rfqId: string
  supplierId: string
  supplierCode?: string
  supplierName?: string
  currency: string
  leadTimeDays: number
  paymentTerms?: string
  status: RfqBidStatus | string
  totalAmount: number | string
  score?: number | string
  notes?: string
  isShortestLeadTime?: boolean
  isLowestTotal?: boolean
  lines?: RfqBidLineDto[]
}

export interface RfqDto {
  id: string
  rfqNo: string
  prId?: string
  prNo?: string
  title: string
  deadlineDate: string
  status: RfqStatus | string
  awardedBidId?: string
  awardedPoId?: string
  awardedPoNo?: string
  notes?: string
  bidCount?: number
  lineCount?: number
  version?: number
  lines?: RfqLineDto[]
  bids?: RfqBidDto[]
}

export interface RfqComparisonLineCellDto {
  rfqLineId: string
  bidId: string
  supplierId: string
  unitPrice: number | string
  taxRate: number | string
  lineTotal: number | string
  isLowestUnitPrice?: boolean
}

export interface RfqComparisonLineRowDto {
  rfqLineId: string
  productId: string
  sku?: string
  productName?: string
  qty: number | string
  uomCode?: string
  lowestUnitPrice?: number | string
  cells: RfqComparisonLineCellDto[]
}

export interface RfqComparisonDto {
  rfqId: string
  rfqNo: string
  title: string
  status: RfqStatus | string
  deadlineDate: string
  prNo?: string
  awardedBidId?: string
  awardedPoNo?: string
  lowestBidId?: string
  shortestLeadTimeBidId?: string
  recommendedBidId?: string
  bids: RfqBidDto[]
  lines: RfqComparisonLineRowDto[]
}

export interface RfqLineRequest {
  productId: string
  qty: number
  uomCode?: string
  notes?: string
}

export interface CreateRfqRequest {
  prId?: string
  title: string
  deadlineDate: string
  notes?: string
  lines: RfqLineRequest[]
}

export interface RfqBidLineRequest {
  rfqLineId: string
  unitPrice: number
  taxRate?: number
}

export interface SubmitRfqBidRequest {
  supplierId: string
  currency?: string
  leadTimeDays: number
  paymentTerms?: string
  notes?: string
  lines: RfqBidLineRequest[]
}

export interface AwardRfqRequest {
  bidId: string
  warehouseId: string
}

export interface AwardRfqResponse {
  rfqId?: string
  rfqNo?: string
  bidId?: string
  poId?: string
  poNo?: string
  status?: string
}

export interface RfqListParams {
  page: number
  size: number
  search?: string
  status?: string
}

/* ============================================================================
 * #103 — B2B Price Lists & Volume Discounts (/sales/price-lists)
 * ============================================================================ */

export type PriceTier = 'RETAIL' | 'WHOLESALE' | 'VIP'

export interface PriceListRuleDto {
  id?: string
  productId: string
  sku?: string
  productName?: string
  minQty: number | string
  unitPrice: number | string
  discountRate: number | string
  notes?: string
}

export interface PriceListDto {
  id: string
  code: string
  name: string
  tier: PriceTier
  currency: string
  effectiveFrom: string
  effectiveTo?: string | null
  isActive: boolean
  ruleCount?: number
  version?: number
  rules?: PriceListRuleDto[]
}

export interface PriceListRuleRequest {
  productId: string
  minQty: number
  unitPrice: number
  discountRate?: number
  notes?: string
}

export interface SavePriceListRequest {
  code: string
  name: string
  tier: PriceTier
  currency?: string
  effectiveFrom: string
  effectiveTo?: string | null
  isActive?: boolean
  rules: PriceListRuleRequest[]
  version?: number
}

export interface ResolvedPriceDto {
  matched: boolean
  priceListId?: string
  priceListCode?: string
  priceListName?: string
  tier?: PriceTier | string
  currency?: string
  unitPrice: number | string
  discountRate: number | string
  minQty?: number | string
  finalUnitPrice?: number | string
  asOfDate?: string
}

export interface PriceListParams {
  page: number
  size: number
  search?: string
  tier?: string
  isActive?: boolean
}

export interface ResolvePriceParams {
  customerId: string
  productId: string
  qty: number
  asOfDate?: string
}

/* ============================================================================
 * #104 — Auto-Reorder Scanner & Draft PR Suggestions
 * ============================================================================ */

export type ReorderSuggestionStatus = 'OPEN' | 'CONVERTED' | 'DISMISSED'

export interface ReorderSuggestionDto {
  id: string
  warehouseId: string
  warehouseCode?: string
  warehouseName?: string
  productId: string
  sku?: string
  productName?: string
  uomCode?: string
  preferredSupplierId?: string | null
  preferredSupplierName?: string | null
  availableQty: number | string
  incomingPoQty: number | string
  minStockLevel: number | string
  maxStockLevel?: number | string | null
  suggestedQty: number | string
  status: ReorderSuggestionStatus | string
  generatedPrId?: string | null
  generatedPrNo?: string | null
  createdAt?: string
  updatedAt?: string
}

export interface ReorderListParams {
  page: number
  size: number
  status?: string
  warehouseId?: string
  search?: string
}

export interface ScanReorderResultDto {
  scannedCount?: number
  createdCount?: number
  updatedCount?: number
  openCount?: number
}

export interface GenerateDraftPrResponse {
  createdPrIds?: string[]
  createdPrNos?: string[]
  convertedCount?: number
}

/* ============================================================================
 * #105 — Serial Number Tracking & Warranty Lookup (/inventory/serials)
 * ============================================================================ */

export type SerialStatus = 'IN_STOCK' | 'RESERVED' | 'DELIVERED' | 'RETURNED' | 'DEFECTIVE'

export interface StockSerialDto {
  id: string
  serialNo: string
  productId: string
  sku?: string
  productName?: string
  warehouseId: string
  warehouseCode?: string
  warehouseName?: string
  status: SerialStatus | string
  grnId?: string | null
  grnNo?: string | null
  supplierId?: string | null
  supplierName?: string | null
  doId?: string | null
  doNo?: string | null
  customerId?: string | null
  customerName?: string | null
  receivedDate?: string | null
  deliveredDate?: string | null
  warrantyEndDate?: string | null
  warrantyMonths?: number | null
  notes?: string | null
  version?: number
}

export interface WarrantyLookupDto {
  serialNo: string
  productId?: string
  sku?: string
  productName?: string
  warehouseCode?: string
  warehouseName?: string
  status: SerialStatus | string
  supplierName?: string | null
  grnNo?: string | null
  doNo?: string | null
  customerName?: string | null
  receivedDate?: string | null
  deliveredDate?: string | null
  warrantyEndDate?: string | null
  warrantyMonths?: number | null
  underWarranty: boolean
  daysRemaining?: number | null
  notes?: string | null
}

export interface SerialListParams {
  page: number
  size: number
  search?: string
  productId?: string
  warehouseId?: string
  status?: string
}

export interface RegisterSerialsRequest {
  productId: string
  warehouseId: string
  grnId?: string
  supplierId?: string
  receivedDate?: string
  serialNumbers: string[]
  notes?: string
}

export interface RegisterSerialsResponse {
  registeredCount?: number
  serials?: StockSerialDto[]
}

export interface DispatchSerialsRequest {
  doId?: string
  customerId?: string
  deliveredDate?: string
  serialNumbers: string[]
}

/* ============================================================================
 * API Client
 * ============================================================================ */

export const phase7OpsApi = {
  // #102 — RFQ & Bid Comparison
  async listRfqs(params: RfqListParams): Promise<PageResponse<RfqDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<RfqDto> | RfqDto[]>>(
      '/purchasing/rfqs',
      { params },
    )
    return toPageResponse(data.data, params.page, params.size)
  },

  async getRfq(id: string): Promise<RfqDto> {
    const { data } = await http.get<ApiResponse<RfqDto>>(`/purchasing/rfqs/${id}`)
    return data.data
  },

  async createRfq(payload: CreateRfqRequest): Promise<RfqDto> {
    const { data } = await http.post<ApiResponse<RfqDto>>('/purchasing/rfqs', payload)
    return data.data
  },

  async submitBid(rfqId: string, payload: SubmitRfqBidRequest): Promise<RfqBidDto> {
    const { data } = await http.post<ApiResponse<RfqBidDto>>(
      `/purchasing/rfqs/${rfqId}/bids`,
      payload,
    )
    return data.data
  },

  async getRfqComparison(rfqId: string): Promise<RfqComparisonDto> {
    const { data } = await http.get<ApiResponse<RfqComparisonDto>>(
      `/purchasing/rfqs/${rfqId}/comparison`,
    )
    return data.data
  },

  async awardRfq(rfqId: string, payload: AwardRfqRequest): Promise<AwardRfqResponse> {
    const { data } = await http.post<ApiResponse<AwardRfqResponse>>(
      `/purchasing/rfqs/${rfqId}/award`,
      payload,
    )
    return data.data
  },

  // #103 — B2B Price Lists
  async listPriceLists(params: PriceListParams): Promise<PageResponse<PriceListDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<PriceListDto> | PriceListDto[]>>(
      '/sales/price-lists',
      { params },
    )
    return toPageResponse(data.data, params.page, params.size)
  },

  async createPriceList(payload: SavePriceListRequest): Promise<PriceListDto> {
    const { data } = await http.post<ApiResponse<PriceListDto>>('/sales/price-lists', payload)
    return data.data
  },

  async updatePriceList(id: string, payload: SavePriceListRequest): Promise<PriceListDto> {
    const { data } = await http.put<ApiResponse<PriceListDto>>(
      `/sales/price-lists/${id}`,
      payload,
    )
    return data.data
  },

  async resolvePrice(params: ResolvePriceParams): Promise<ResolvedPriceDto> {
    const { data } = await http.get<ApiResponse<ResolvedPriceDto>>(
      '/sales/price-lists/resolve',
      { params },
    )
    return data.data
  },

  // #104 — Auto-Reorder Scanner
  async listReorderSuggestions(
    params: ReorderListParams,
  ): Promise<PageResponse<ReorderSuggestionDto>> {
    const { data } = await http.get<
      ApiResponse<PageResponse<ReorderSuggestionDto> | ReorderSuggestionDto[]>
    >('/inventory/reorder-suggestions', { params })
    return toPageResponse(data.data, params.page, params.size)
  },

  async scanReorderSuggestions(): Promise<ScanReorderResultDto> {
    const { data } = await http.post<ApiResponse<ScanReorderResultDto>>(
      '/inventory/reorder-suggestions/scan',
    )
    return data.data
  },

  async generateDraftPrs(suggestionIds: string[]): Promise<GenerateDraftPrResponse> {
    const { data } = await http.post<ApiResponse<GenerateDraftPrResponse>>(
      '/inventory/reorder-suggestions/generate-pr',
      { suggestionIds },
    )
    return data.data
  },

  async dismissReorderSuggestion(id: string, reason?: string): Promise<ReorderSuggestionDto> {
    const { data } = await http.post<ApiResponse<ReorderSuggestionDto>>(
      `/inventory/reorder-suggestions/${id}/dismiss`,
      { reason },
    )
    return data.data
  },

  // #105 — Serial Number & Warranty Tracking
  async listSerials(params: SerialListParams): Promise<PageResponse<StockSerialDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<StockSerialDto> | StockSerialDto[]>>(
      '/inventory/serials',
      { params },
    )
    return toPageResponse(data.data, params.page, params.size)
  },

  async lookupWarranty(serialNo: string): Promise<WarrantyLookupDto> {
    const { data } = await http.get<ApiResponse<WarrantyLookupDto>>(
      `/inventory/serials/warranty/${encodeURIComponent(serialNo.trim())}`,
    )
    return data.data
  },

  async registerSerials(payload: RegisterSerialsRequest): Promise<RegisterSerialsResponse> {
    const { data } = await http.post<ApiResponse<RegisterSerialsResponse>>(
      '/inventory/serials/register',
      payload,
    )
    return data.data
  },

  async dispatchSerials(payload: DispatchSerialsRequest): Promise<StockSerialDto[]> {
    const { data } = await http.post<ApiResponse<StockSerialDto[]>>(
      '/inventory/serials/dispatch',
      payload,
    )
    return data.data
  },
}
