import axios from 'axios'
import { http } from './http'
import type { ApiResponse } from './types'

// ---------------------------------------------------------------------------
// Shared endpoint availability check (404 / 501 / 503 / network offline)
// ---------------------------------------------------------------------------

export function isEndpointUnavailable(error: unknown): boolean {
  if (!axios.isAxiosError(error)) return false
  if (!error.response) return true
  const status = error.response.status
  return status === 404 || status === 501 || status === 503
}

// ---------------------------------------------------------------------------
// #106 Bank Reconciliation
// ---------------------------------------------------------------------------

export type BankMatchStatus = 'UNMATCHED' | 'SUGGESTED' | 'RECONCILED' | 'IGNORED'

export interface BankStatementDto {
  id: string
  statementNo: string
  accountCode: string
  fileName: string
  importedAt: string
  totalLines: number
  matchedLines: number
}

export interface BankStatementLineDto {
  id: string
  statementId: string
  txDate: string
  reference?: string | null
  description?: string | null
  amount: string | number
  matchStatus: BankMatchStatus
  suggestedDocType?: string | null
  suggestedDocId?: string | null
  suggestedDocNo?: string | null
  confidence?: string | number | null
  paymentId?: string | null
}

export interface ReconcileLineOverride {
  lineId: string
  docType?: string
  docId?: string
}

export interface ReconcileBankLinesRequest {
  lineIds: string[]
  overrides?: ReconcileLineOverride[]
}

export interface ReconcileBankLinesResult {
  reconciledCount?: number
  paymentIds?: string[]
  lines?: BankStatementLineDto[]
}

// ---------------------------------------------------------------------------
// #107 Departmental Budgets
// ---------------------------------------------------------------------------

export type BudgetStatus = 'OK' | 'WARNING' | 'EXCEEDED'

export interface DepartmentBudgetDto {
  id: string
  fiscalPeriodId: string
  fiscalPeriodCode?: string
  departmentId: string
  departmentCode?: string
  departmentName?: string
  accountId: string
  accountCode?: string
  accountName?: string
  budgetAmount: string | number
  warningThresholdPct: string | number
  notes?: string | null
  version?: number
}

export interface BudgetVsActualRowDto {
  id: string
  fiscalPeriodId: string
  fiscalPeriodCode?: string
  departmentId: string
  departmentCode?: string
  departmentName: string
  accountId: string
  accountCode: string
  accountName: string
  budgetAmount: string | number
  actualAmount: string | number
  remainingAmount: string | number
  utilizationPct: string | number
  warningThresholdPct?: string | number
  status: BudgetStatus
  notes?: string | null
  version?: number
}

export interface SaveBudgetRequest {
  fiscalPeriodId: string
  departmentId: string
  accountId: string
  budgetAmount: number
  warningThresholdPct?: number
  notes?: string
  version?: number
}

// ---------------------------------------------------------------------------
// #108 Multi-Level Approval Rules Engine
// ---------------------------------------------------------------------------

export type ApprovalDocType =
  | 'PR'
  | 'PO'
  | 'SO'
  | 'STOCK_ADJUSTMENT'
  | 'LEAVE_REQUEST'

export type ApprovalStepStatus = 'WAITING' | 'PENDING' | 'APPROVED' | 'REJECTED'

export interface ApprovalRuleStepDto {
  id?: string
  stepOrder: number
  requiredRoleCode: string
  stepLabel: string
}

export interface ApprovalRuleDto {
  id: string
  code: string
  name: string
  docType: ApprovalDocType
  minAmount: string | number
  maxAmount?: string | number | null
  isActive: boolean
  priority: number
  steps: ApprovalRuleStepDto[]
}

export interface SaveApprovalRuleRequest {
  code: string
  name: string
  docType: ApprovalDocType
  minAmount: number
  maxAmount?: number | null
  isActive: boolean
  priority: number
  steps: Array<{
    stepOrder: number
    requiredRoleCode: string
    stepLabel: string
  }>
}

export interface ApprovalInstanceStepDto {
  id: string
  stepOrder: number
  requiredRoleCode: string
  stepLabel?: string | null
  status: ApprovalStepStatus
  actedBy?: string | null
  actedAt?: string | null
  reason?: string | null
}

export interface ApprovalInstanceDto {
  id: string
  docType: ApprovalDocType
  docId: string
  docNo: string
  ruleId?: string | null
  ruleName?: string | null
  currentStep: number
  totalSteps: number
  status: 'PENDING' | 'APPROVED' | 'REJECTED'
  createdAt: string
  updatedAt?: string | null
  steps: ApprovalInstanceStepDto[]
}

export interface ActApprovalInstanceRequest {
  action: 'APPROVE' | 'REJECT'
  reason?: string
}

// ---------------------------------------------------------------------------
// #110 End-to-End Document Traceability Graph
// ---------------------------------------------------------------------------

export type TraceabilityEntityType =
  | 'PR'
  | 'PO'
  | 'GRN'
  | 'BILL'
  | 'QT'
  | 'SO'
  | 'DO'
  | 'INVOICE'
  | 'RETURN'

export interface TraceabilityNodeDto {
  id: string
  entityType: string
  docNo: string
  date?: string | null
  status: string
  amount?: string | number | null
  route?: string | null
}

export interface TraceabilityEdgeDto {
  fromId: string
  toId: string
  relation: string
}

export interface TraceabilityGraphDto {
  rootType: string
  rootId: string
  nodes: TraceabilityNodeDto[]
  edges: TraceabilityEdgeDto[]
}

// ---------------------------------------------------------------------------
// API Client
// ---------------------------------------------------------------------------

export const phase7GovApi = {
  // #106 Bank Reconciliation
  async listBankStatements(): Promise<BankStatementDto[]> {
    const { data } = await http.get<ApiResponse<BankStatementDto[]>>(
      '/accounting/bank-reconciliation/statements',
    )
    return data.data
  },

  async listBankStatementLines(statementId: string): Promise<BankStatementLineDto[]> {
    const { data } = await http.get<ApiResponse<BankStatementLineDto[]>>(
      `/accounting/bank-reconciliation/statements/${statementId}/lines`,
    )
    return data.data
  },

  async importBankStatementCsv(file: File, accountCode = '1020'): Promise<BankStatementDto> {
    const formData = new FormData()
    formData.append('file', file)
    formData.append('accountCode', accountCode)
    const { data } = await http.post<ApiResponse<BankStatementDto>>(
      '/accounting/bank-reconciliation/import-csv',
      formData,
      {
        headers: { 'Content-Type': 'multipart/form-data' },
      },
    )
    return data.data
  },

  async reconcileBankLines(payload: ReconcileBankLinesRequest): Promise<ReconcileBankLinesResult> {
    const { data } = await http.post<ApiResponse<ReconcileBankLinesResult>>(
      '/accounting/bank-reconciliation/reconcile',
      payload,
    )
    return data.data
  },

  // #107 Departmental Budgets
  async listBudgets(params?: {
    fiscalPeriodId?: string
    departmentId?: string
  }): Promise<DepartmentBudgetDto[]> {
    const { data } = await http.get<ApiResponse<DepartmentBudgetDto[]>>(
      '/accounting/budgets',
      { params },
    )
    return data.data
  },

  async getBudgetsVsActual(params?: {
    fiscalPeriodId?: string
    departmentId?: string
  }): Promise<BudgetVsActualRowDto[]> {
    const { data } = await http.get<ApiResponse<BudgetVsActualRowDto[]>>(
      '/accounting/budgets/vs-actual',
      { params },
    )
    return data.data
  },

  async createBudget(payload: SaveBudgetRequest): Promise<DepartmentBudgetDto> {
    const { data } = await http.post<ApiResponse<DepartmentBudgetDto>>(
      '/accounting/budgets',
      payload,
    )
    return data.data
  },

  async updateBudget(id: string, payload: SaveBudgetRequest): Promise<DepartmentBudgetDto> {
    const { data } = await http.put<ApiResponse<DepartmentBudgetDto>>(
      `/accounting/budgets/${id}`,
      payload,
    )
    return data.data
  },

  // #108 Multi-Level Approval Rules Engine
  async listApprovalRules(): Promise<ApprovalRuleDto[]> {
    const { data } = await http.get<ApiResponse<ApprovalRuleDto[]>>('/approvals/rules')
    return data.data
  },

  async createApprovalRule(payload: SaveApprovalRuleRequest): Promise<ApprovalRuleDto> {
    const { data } = await http.post<ApiResponse<ApprovalRuleDto>>(
      '/approvals/rules',
      payload,
    )
    return data.data
  },

  async updateApprovalRule(
    id: string,
    payload: SaveApprovalRuleRequest,
  ): Promise<ApprovalRuleDto> {
    const { data } = await http.put<ApiResponse<ApprovalRuleDto>>(
      `/approvals/rules/${id}`,
      payload,
    )
    return data.data
  },

  async listApprovalInstances(params?: {
    docType?: ApprovalDocType
    docId?: string
  }): Promise<ApprovalInstanceDto[]> {
    const { data } = await http.get<ApiResponse<ApprovalInstanceDto[]>>(
      '/approvals/instances',
      { params },
    )
    return data.data
  },

  async actOnApprovalInstance(
    id: string,
    payload: ActApprovalInstanceRequest,
  ): Promise<ApprovalInstanceDto> {
    const { data } = await http.post<ApiResponse<ApprovalInstanceDto>>(
      `/approvals/instances/${id}/act`,
      payload,
    )
    return data.data
  },

  // #110 End-to-End Document Traceability Graph
  async getTraceabilityGraph(params: {
    entityType: TraceabilityEntityType
    entityId: string
  }): Promise<TraceabilityGraphDto> {
    const { data } = await http.get<ApiResponse<TraceabilityGraphDto>>(
      '/reporting/traceability',
      { params },
    )
    return data.data
  },
}
