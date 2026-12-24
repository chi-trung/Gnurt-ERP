import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { AlertCircle, Eye, EyeOff } from 'lucide-react'
import { authApi } from '@/api/authApi'
import { extractApiErrorMessage } from '@/api/http'
import { Button } from '@/components/ui/Button'
import { useAuthStore } from '@/stores/authStore'

/**
 * Corporate minimal Sign In screen.
 * Intentionally avoids marketing hero layouts, gradients, or floating glossy cards.
 * Ref: docs/05-frontend-spec.md#1
 */
export function LoginPage() {
  const navigate = useNavigate()
  const setSession = useAuthStore((state) => state.setSession)

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    if (!email.trim() || !password) {
      setError('Please enter both your corporate email and password.')
      return
    }

    setSubmitting(true)
    setError(null)
    try {
      const result = await authApi.login({
        email: email.trim(),
        password,
      })
      setSession(result.accessToken, result.refreshToken, result.user)
      navigate('/dashboard', { replace: true })
    } catch (err) {
      const parsed = extractApiErrorMessage(err)
      setError(parsed.message)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="flex min-h-screen w-full flex-col bg-canvas text-ink">
      {/* Subtle top corporate rule */}
      <header className="flex h-[48px] items-center justify-between border-b border-border bg-surface px-6">
        <div className="flex items-center gap-2">
          <div className="flex h-6 w-6 items-center justify-center rounded-[3px] bg-brand font-mono text-[11px] font-semibold text-white">
            GE
          </div>
          <span className="text-[13px] font-semibold tracking-tight text-ink">
            gnurt-erp
          </span>
          <span className="hidden text-border-strong sm:inline">|</span>
          <span className="hidden text-[12px] text-ink-muted sm:inline">
            Gnurt Distribution Co., Ltd.
          </span>
        </div>
        <span className="font-mono text-[11px] text-ink-muted">
          INTERNAL PORTAL
        </span>
      </header>

      {/* Centered flat ledger-style form */}
      <main className="flex flex-1 items-center justify-center p-4">
        <div className="w-full max-w-[380px] rounded-[4px] border border-border-strong bg-surface">
          <div className="border-b border-border px-6 py-4">
            <h1 className="text-[17px] font-semibold tracking-tight text-ink">
              Sign in to workspace
            </h1>
            <p className="mt-0.5 text-[12.5px] text-ink-secondary">
              Use your assigned company account credentials.
            </p>
          </div>

          <form onSubmit={handleSubmit} className="space-y-4 px-6 py-5" noValidate>
            {error && (
              <div className="flex items-start gap-2 rounded-[3px] border border-status-danger/30 bg-[#fef2f2] px-3 py-2 text-[12px] text-status-danger">
                <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" strokeWidth={1.8} />
                <span>{error}</span>
              </div>
            )}

            <div className="space-y-1">
              <label
                htmlFor="login-email"
                className="block text-[12px] font-medium text-ink"
              >
                Email
              </label>
              <input
                id="login-email"
                type="email"
                autoComplete="username"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="name@gnurt-erp.local"
                className="h-[36px] w-full rounded-[3px] border border-border-strong bg-surface px-3 text-[13px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none focus:ring-1 focus:ring-brand/30"
              />
            </div>

            <div className="space-y-1">
              <label
                htmlFor="login-password"
                className="block text-[12px] font-medium text-ink"
              >
                Password
              </label>
              <div className="relative">
                <input
                  id="login-password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Enter password"
                  className="h-[36px] w-full rounded-[3px] border border-border-strong bg-surface pl-3 pr-9 text-[13px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none focus:ring-1 focus:ring-brand/30"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  className="absolute right-2 top-1/2 -translate-y-1/2 rounded-[2px] p-1 text-ink-muted hover:text-ink"
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                >
                  {showPassword ? (
                    <EyeOff className="h-3.5 w-3.5" strokeWidth={1.7} />
                  ) : (
                    <Eye className="h-3.5 w-3.5" strokeWidth={1.7} />
                  )}
                </button>
              </div>
            </div>

            <Button
              type="submit"
              variant="primary"
              size="md"
              loading={submitting}
              className="w-full"
            >
              Sign in
            </Button>
          </form>

          <div className="border-t border-border bg-canvas/60 px-6 py-3 text-[11px] text-ink-muted">
            Access is restricted to authorized personnel. All sign-in and operational
            actions are logged.
          </div>
        </div>
      </main>
    </div>
  )
}
