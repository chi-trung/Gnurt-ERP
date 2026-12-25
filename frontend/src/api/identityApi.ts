import { http } from './http'
import type { ApiResponse, PageResponse } from './types'

export interface IdentityUserDto {
  id: string
  email: string
  fullName: string
  phone?: string
  branchId: string
  branchCode: string
  branchName: string
  departmentName?: string
  roles: string[]
  status: 'ACTIVE' | 'LOCKED'
  lastLoginAt?: string
  createdAt: string
}

export interface UpsertUserPayload {
  email: string
  fullName: string
  phone?: string
  password?: string
  branchId?: string
  departmentId?: string
  roleCodes: string[]
}

export interface PermissionDto {
  id: string
  code: string
  module: string
  description: string
}

export interface RoleDto {
  id: string
  code: string
  name: string
  description: string
  isSystem: boolean
  permissionCodes: string[]
}

export interface AuditLogDto {
  id: string
  actorId?: string
  actorEmail: string
  action: string
  entityType: string
  entityId: string
  entityNo?: string
  beforeJson?: Record<string, unknown> | null
  afterJson?: Record<string, unknown> | null
  ipAddress?: string
  createdAt: string
}

export interface UserListParams {
  page: number
  size: number
  search?: string
  status?: string
}

export interface AuditLogParams {
  page: number
  size: number
  entityType?: string
  actorId?: string
  fromDate?: string
  toDate?: string
}

export const identityApi = {
  async listUsers(params: UserListParams): Promise<PageResponse<IdentityUserDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<IdentityUserDto>>>(
      '/identity/users',
      { params },
    )
    return data.data
  },

  async createUser(payload: UpsertUserPayload): Promise<IdentityUserDto> {
    const { data } = await http.post<ApiResponse<IdentityUserDto>>(
      '/identity/users',
      payload,
    )
    return data.data
  },

  async updateUser(id: string, payload: Partial<UpsertUserPayload>): Promise<IdentityUserDto> {
    const { data } = await http.put<ApiResponse<IdentityUserDto>>(
      `/identity/users/${id}`,
      payload,
    )
    return data.data
  },

  async updateUserStatus(
    id: string,
    status: 'ACTIVE' | 'LOCKED',
    reason?: string,
  ): Promise<IdentityUserDto> {
    const { data } = await http.patch<ApiResponse<IdentityUserDto>>(
      `/identity/users/${id}/status`,
      { status, reason },
    )
    return data.data
  },

  async listRoles(): Promise<RoleDto[]> {
    const { data } = await http.get<ApiResponse<RoleDto[]>>('/identity/roles')
    return data.data
  },

  async listPermissions(): Promise<PermissionDto[]> {
    const { data } = await http.get<ApiResponse<PermissionDto[]>>('/identity/permissions')
    return data.data
  },

  async updateRolePermissions(roleId: string, permissionCodes: string[]): Promise<RoleDto> {
    const { data } = await http.put<ApiResponse<RoleDto>>(
      `/identity/roles/${roleId}/permissions`,
      { permissionCodes },
    )
    return data.data
  },

  async listAuditLogs(params: AuditLogParams): Promise<PageResponse<AuditLogDto>> {
    const { data } = await http.get<ApiResponse<PageResponse<AuditLogDto>>>(
      '/identity/audit-logs',
      { params },
    )
    return data.data
  },
}
