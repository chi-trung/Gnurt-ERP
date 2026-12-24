import { http } from './http'
import type { ApiResponse, AuthTokenPayload, AuthUser } from './types'

export interface LoginRequest {
  email: string
  password: string
}

export const authApi = {
  async login(payload: LoginRequest): Promise<AuthTokenPayload> {
    const { data } = await http.post<ApiResponse<AuthTokenPayload>>(
      '/auth/login',
      payload,
    )
    return data.data
  },

  async logout(refreshToken: string): Promise<void> {
    await http.post('/auth/logout', { refreshToken })
  },

  async me(): Promise<AuthUser> {
    const { data } = await http.get<ApiResponse<AuthUser>>('/auth/me')
    return data.data
  },
}
