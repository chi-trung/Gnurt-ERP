import { create } from 'zustand'
import type { AuthUser } from '@/api/types'

const SESSION_KEY = 'gnurt-erp-session'

interface PersistedSession {
  accessToken: string
  refreshToken: string
  user: AuthUser
}

function loadSession(): PersistedSession | null {
  try {
    if (typeof window === 'undefined' || !window.sessionStorage) return null
    const raw = window.sessionStorage.getItem(SESSION_KEY)
    if (!raw) return null
    return JSON.parse(raw) as PersistedSession
  } catch {
    return null
  }
}

function saveSession(session: PersistedSession | null) {
  try {
    if (typeof window === 'undefined' || !window.sessionStorage) return
    if (session) {
      window.sessionStorage.setItem(SESSION_KEY, JSON.stringify(session))
    } else {
      window.sessionStorage.removeItem(SESSION_KEY)
    }
  } catch {
    // ignore storage errors
  }
}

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

const initial = loadSession()

export const useAuthStore = create<AuthState>((set, get) => ({
  accessToken: initial?.accessToken ?? null,
  refreshToken: initial?.refreshToken ?? null,
  user: initial?.user ?? null,
  permissions: new Set<string>(initial?.user.permissions ?? []),

  setSession: (accessToken, refreshToken, user) => {
    saveSession({ accessToken, refreshToken, user })
    set({
      accessToken,
      refreshToken,
      user,
      permissions: new Set(user.permissions),
    })
  },

  setTokens: (accessToken, refreshToken) => {
    const user = get().user
    if (user) {
      saveSession({ accessToken, refreshToken, user })
    }
    set({
      accessToken,
      refreshToken,
    })
  },

  clearSession: () => {
    saveSession(null)
    set({
      accessToken: null,
      refreshToken: null,
      user: null,
      permissions: new Set<string>(),
    })
  },

  hasPermission: (permission) => {
    if (!permission) return true
    const { permissions, user } = get()
    if (!user) return false
    return user.roles.includes('ADMIN') || permissions.has(permission)
  },
}))
