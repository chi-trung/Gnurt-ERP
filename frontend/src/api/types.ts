export interface ApiResponse<T> {
  success: boolean
  data: T
  message?: string
  timestamp: string
  traceId: string
}

export interface ApiErrorDetail {
  field: string
  message: string
}

export interface ApiErrorResponse {
  success: false
  error: {
    code: string
    message: string
    details?: ApiErrorDetail[]
  }
  timestamp: string
  traceId: string
}

export interface PageResponse<T> {
  items: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface AuthUser {
  id: string
  email: string
  fullName: string
  branchId: string
  branchCode: string
  branchName: string
  roles: string[]
  permissions: string[]
}

export interface AuthTokenPayload {
  accessToken: string
  refreshToken: string
  user: AuthUser
}
