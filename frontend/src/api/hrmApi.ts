import { http } from './http'
import type { ApiResponse, PageResponse } from './types'

export interface EmployeeDto {
  id: string
  employeeCode: string
  userId?: string
  fullName: string
  email: string
  phone?: string
  departmentId?: string
  departmentName: string
  branchId?: string
  branchCode: string
  positionTitle: string
  hireDate?: string
  baseSalary: string | number
  status: 'ACTIVE' | 'INACTIVE' | 'TERMINATED'
}

export interface CreateEmployeePayload {
  employeeCode: string
  userId?: string
  fullName: string
  email: string
  phone?: string
  departmentId?: string
  branchId?: string
  positionTitle?: string
  hireDate?: string
  baseSalary: number
  status?: 'ACTIVE' | 'INACTIVE' | 'TERMINATED'
}

export interface LeaveRequestDto {
  id: string
  employeeCode: string
  employeeName: string
  leaveType: 'ANNUAL' | 'SICK' | 'UNPAID'
  startDate: string
  endDate: string
  totalDays: string | number
  reason: string
  status: string
}

export interface PayrollRunDto {
  id: string
  payrollNo: string
  periodMonth: string
  totalGross: string | number
  totalDeduction: string | number
  totalNet: string | number
  status: string
}

export interface GeneratePayrollRequest {
  periodMonth: string
}

export const hrmApi = {
  async listEmployees(params: { page: number; size: number; search?: string }): Promise<PageResponse<EmployeeDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<EmployeeDto>>>('/hrm/employees', { params })
    return data.data
  },

  async createEmployee(payload: CreateEmployeePayload): Promise<EmployeeDto> {
    const { data } = await http.post<ApiResponse<EmployeeDto>>('/hrm/employees', payload)
    return data.data
  },

  async listLeaveRequests(params: { page: number; size: number; status?: string }): Promise<PageResponse<LeaveRequestDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<LeaveRequestDto>>>('/hrm/leave-requests', { params })
    return data.data
  },

  async approveLeave(id: string): Promise<LeaveRequestDto> {
    const { data } = await http.post<ApiResponse<LeaveRequestDto>>(`/hrm/leave-requests/${id}/approve`)
    return data.data
  },

  async rejectLeave(id: string, reason: string): Promise<LeaveRequestDto> {
    const { data } = await http.post<ApiResponse<LeaveRequestDto>>(`/hrm/leave-requests/${id}/reject`, { reason })
    return data.data
  },

  async listPayrollRuns(): Promise<PayrollRunDto[]> {
    const { data } = await http.get<ApiResponse<PayrollRunDto[]>>('/hrm/payroll-runs')
    return data.data
  },

  async generatePayrollRun(payload: GeneratePayrollRequest): Promise<PayrollRunDto> {
    const { data } = await http.post<ApiResponse<PayrollRunDto>>('/hrm/payroll-runs', payload)
    return data.data
  },

  async transitionPayroll(id: string, action: 'approve' | 'post' | 'pay'): Promise<PayrollRunDto> {
    const { data } = await http.post<ApiResponse<PayrollRunDto>>(`/hrm/payroll-runs/${id}/${action}`)
    return data.data
  },
}
