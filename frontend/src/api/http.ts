import axios, {
  type AxiosError,
  type AxiosInstance,
  type InternalAxiosRequestConfig,
} from 'axios'
import { useAuthStore } from '@/stores/authStore'
import type { ApiErrorResponse, ApiResponse, AuthTokenPayload } from './types'

interface RetryableConfig extends InternalAxiosRequestConfig {
  _retry?: boolean
}

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? '/api/v1'

export const http: AxiosInstance = axios.create({
  baseURL: API_BASE_URL,
  timeout: 20_000,
  headers: {
    'Content-Type': 'application/json',
  },
})

let isRefreshing = false
let failedQueue: Array<{
  resolve: (token: string) => void
  reject: (error: unknown) => void
}> = []

function flushQueue(error: unknown, token: string | null) {
  failedQueue.forEach(({ resolve, reject }) => {
    if (error || !token) {
      reject(error)
    } else {
      resolve(token)
    }
  })
  failedQueue = []
}

function generateIdempotencyKey(): string {
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) {
    return crypto.randomUUID()
  }
  return `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

const IDEMPOTENT_PATH_PATTERN = /\/(confirm|post|pay|payments|approve|reject|cancel|reverse|close)(\/|$)/

http.interceptors.request.use((config) => {
  const { accessToken } = useAuthStore.getState()
  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`
  }

  // Attach Idempotency-Key automatically for critical state-changing POST endpoints
  if (
    config.method?.toLowerCase() === 'post' &&
    config.url &&
    IDEMPOTENT_PATH_PATTERN.test(config.url) &&
    !config.headers['Idempotency-Key']
  ) {
    config.headers['Idempotency-Key'] = generateIdempotencyKey()
  }

  return config
})

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ApiErrorResponse>) => {
    const originalRequest = error.config as RetryableConfig | undefined
    const status = error.response?.status

    if (
      status !== 401 ||
      !originalRequest ||
      originalRequest._retry ||
      originalRequest.url?.includes('/auth/login') ||
      originalRequest.url?.includes('/auth/refresh')
    ) {
      return Promise.reject(error)
    }

    if (isRefreshing) {
      return new Promise<string>((resolve, reject) => {
        failedQueue.push({ resolve, reject })
      }).then((newToken) => {
        originalRequest.headers.Authorization = `Bearer ${newToken}`
        return http(originalRequest)
      })
    }

    originalRequest._retry = true
    isRefreshing = true

    const { refreshToken, setTokens, clearSession } = useAuthStore.getState()
    if (!refreshToken) {
      clearSession()
      isRefreshing = false
      return Promise.reject(error)
    }

    try {
      const { data } = await axios.post<ApiResponse<AuthTokenPayload>>(
        `${API_BASE_URL}/auth/refresh`,
        { refreshToken },
      )
      const nextAccess = data.data.accessToken
      const nextRefresh = data.data.refreshToken
      setTokens(nextAccess, nextRefresh)
      flushQueue(null, nextAccess)
      originalRequest.headers.Authorization = `Bearer ${nextAccess}`
      return http(originalRequest)
    } catch (refreshError) {
      flushQueue(refreshError, null)
      clearSession()
      return Promise.reject(refreshError)
    } finally {
      isRefreshing = false
    }
  },
)

export function extractApiErrorMessage(error: unknown): {
  code: string
  message: string
  traceId?: string
} {
  if (axios.isAxiosError<ApiErrorResponse>(error)) {
    const body = error.response?.data
    if (body?.error) {
      return {
        code: body.error.code,
        message: body.error.message,
        traceId: body.traceId,
      }
    }
    return {
      code: 'NETWORK_ERROR',
      message: error.message || 'Unable to reach server.',
    }
  }
  return {
    code: 'UNKNOWN_ERROR',
    message: error instanceof Error ? error.message : 'Unexpected error occurred.',
  }
}
