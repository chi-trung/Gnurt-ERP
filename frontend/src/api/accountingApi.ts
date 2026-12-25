import { http } from './http'
import type { ApiResponse, PageResponse } from './types'

export interface JournalEntryDto {
  id: string
  entryNo: string
  postingDate: string
  description: string
  sourceType: string
  sourceNo?: string
  totalDebit: string | number
  totalCredit: string | number
  status: string
  reversedById?: string
}

export interface PaymentDto {
  id: string
  paymentNo: string
  paymentType: 'RECEIPT' | 'PAYMENT'
  partnerType: 'CUSTOMER' | 'SUPPLIER'
  partnerName: string
  paymentDate: string
  paymentMethod: 'CASH' | 'BANK_TRANSFER'
  amount: string | number
  status: string
}

export interface FiscalPeriodDto {
  id: string
  code: string
  startDate: string
  endDate: string
  status: 'OPEN' | 'CLOSED'
  closedAt?: string
}

export interface TrialBalanceRowDto {
  id: string
  accountCode: string
  accountName: string
  accountType: string
  totalDebit: string | number
  totalCredit: string | number
}

export interface AgingRowDto {
  id: string
  partnerCode: string
  partnerName: string
  current: string | number
  days1To30: string | number
  days31To60: string | number
  days61To90: string | number
  days90Plus: string | number
  total: string | number
}

export interface ProfitAndLossDto {
  revenue: string | number
  salesReturns: string | number
  cogs: string | number
  grossProfit: string | number
  operatingExpenses: string | number
  netProfit: string | number
}

export interface JournalLineRequest {
  accountId: string
  partnerType?: string
  partnerId?: string
  debit?: number
  credit?: number
  lineNote?: string
}

export interface CreateJournalEntryRequest {
  postingDate: string
  description: string
  sourceType?:
    | 'MANUAL'
    | 'GRN'
    | 'BILL'
    | 'SUPPLIER_PAYMENT'
    | 'DO'
    | 'INVOICE'
    | 'CUSTOMER_RECEIPT'
    | 'SALES_RETURN'
    | 'STOCK_ADJ'
    | 'PAYROLL'
  sourceId?: string
  sourceNo?: string
  lines: JournalLineRequest[]
}

export interface PaymentAllocationRequest {
  targetType: 'SALES_INVOICE' | 'SUPPLIER_BILL'
  targetId: string
  allocatedAmount: number
}

export interface SavePaymentRequest {
  paymentType: 'RECEIPT' | 'PAYMENT'
  partnerType: 'CUSTOMER' | 'SUPPLIER'
  partnerId: string
  paymentDate: string
  paymentMethod: 'CASH' | 'BANK_TRANSFER'
  amount: number
  referenceNote?: string
  allocations?: PaymentAllocationRequest[]
  version?: number
}

export const accountingApi = {
  async listJournals(params: { page: number; size: number; search?: string }): Promise<PageResponse<JournalEntryDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<JournalEntryDto>>>('/accounting/journal-entries', { params })
    return data.data
  },

  async createJournal(payload: CreateJournalEntryRequest): Promise<JournalEntryDto> {
    const { data } = await http.post<ApiResponse<JournalEntryDto>>('/accounting/journal-entries', payload)
    return data.data
  },

  async postJournal(id: string): Promise<JournalEntryDto> {
    const { data } = await http.post<ApiResponse<JournalEntryDto>>(`/accounting/journal-entries/${id}/post`)
    return data.data
  },

  async reverseJournal(id: string, reason: string): Promise<JournalEntryDto> {
    const { data } = await http.post<ApiResponse<JournalEntryDto>>(`/accounting/journal-entries/${id}/reverse`, { reason })
    return data.data
  },

  async listPayments(params: { page: number; size: number; paymentType?: string }): Promise<PageResponse<PaymentDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<PaymentDto>>>('/accounting/payments', { params })
    return data.data
  },

  async createPayment(payload: SavePaymentRequest): Promise<PaymentDto> {
    const { data } = await http.post<ApiResponse<PaymentDto>>('/accounting/payments', payload)
    return data.data
  },

  async postPayment(id: string): Promise<PaymentDto> {
    const { data } = await http.post<ApiResponse<PaymentDto>>(`/accounting/payments/${id}/post`)
    return data.data
  },

  async listPeriods(): Promise<FiscalPeriodDto[]> {
    const { data } = await http.get<ApiResponse<FiscalPeriodDto[]>>('/accounting/fiscal-periods')
    return data.data
  },

  async closePeriod(id: string, reason: string): Promise<FiscalPeriodDto> {
    const { data } = await http.post<ApiResponse<FiscalPeriodDto>>(`/accounting/fiscal-periods/${id}/close`, { reason })
    return data.data
  },

  async getTrialBalance(): Promise<TrialBalanceRowDto[]> {
    const { data } = await http.get<ApiResponse<TrialBalanceRowDto[]>>('/accounting/reports/trial-balance')
    return data.data
  },

  async getProfitAndLoss(): Promise<ProfitAndLossDto> {
    const { data } = await http.get<ApiResponse<ProfitAndLossDto>>('/accounting/reports/profit-and-loss')
    return data.data
  },

  async getArAging(): Promise<AgingRowDto[]> {
    const { data } = await http.get<ApiResponse<AgingRowDto[]>>('/accounting/reports/ar-aging')
    return data.data
  },

  async getApAging(): Promise<AgingRowDto[]> {
    const { data } = await http.get<ApiResponse<AgingRowDto[]>>('/accounting/reports/ap-aging')
    return data.data
  },
}
