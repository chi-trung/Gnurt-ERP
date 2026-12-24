import { create } from 'zustand'
import type { AuthUser } from '@/api/types'

interface AuthState {
  accessToken: string | null
  refreshToken: string | null
  user: AuthUser | null
  permissions: Set<string>
  setSession: (accessToken: string, refreshToken: string, user: AuthUser) => void
  setTokens: (accessToken: string, refreshToken: string) => void
  clearSession: () => void
  hasPermission: (permission?: string) => boolean
}

export const useAuthStore = create<AuthState>((set, get) => ({
  accessToken: null,
  refreshToken: null,
  user: null,
  permissions: new Set<string>(),

  setSession: (accessToken, refreshToken, user) =>
    set({
      accessToken,
      refreshToken,
      user,
      permissions: new Set(user.permissions),
    }),

  setTokens: (accessToken, refreshToken) =>
    set({
      accessToken,
      refreshToken,
    }),

  clearSession: () =>
    set({
      accessToken: null,
      refreshToken: null,
      user: null,
      permissions: new Set<string>(),
    }),

  hasPermission: (permission) => {
    if (!permission) return true
    const { permissions, user } = get()
    // Unauthenticated preview mode before backend auth (#4) is connected returns false
    if (!user) return false
    return user.roles.includes('ADMIN') || permissions.has(permission)
  },
}))
