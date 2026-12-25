import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { AlertCircle, Eye, EyeOff, Globe } from 'lucide-react'
import { authApi } from '@/api/authApi'
import { extractApiErrorMessage } from '@/api/http'
import { Button } from '@/components/ui/Button'
import { UI_TEXT } from '@/i18n/messages'
import { useAuthStore } from '@/stores/authStore'
import { useLocaleStore } from '@/stores/localeStore'

export function LoginPage() {
  const navigate = useNavigate()
  const setSession = useAuthStore((state) => state.setSession)
  const { locale, toggleLocale } = useLocaleStore()
  const t = UI_TEXT[locale]

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    if (!email.trim() || !password) {
      setError(t.loginMissing)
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
      setError(parsed.code === 'NETWORK_ERROR' ? t.apiOfflineTitle : parsed.message)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="flex min-h-screen w-full flex-col bg-canvas text-ink">
      <header className="flex h-[52px] items-center justify-between border-b border-sidebar-border bg-sidebar px-6 text-white">
        <div className="flex items-center gap-2.5">
          <div className="flex h-7 w-7 items-center justify-center rounded-[5px] bg-gradient-to-br from-[#3b82f6] via-[#2563eb] to-[#1d4e89] shadow-[inset_0_1px_0_rgba(255,255,255,0.28)]">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="white" strokeWidth="2.1" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M12 2L3 7l9 5 9-5-9-5z" />
              <path d="M3 12l9 5 9-5" />
              <path d="M3 17l9 5 9-5" />
            </svg>
          </div>
          <span className="text-[13.5px] font-semibold tracking-tight">
            gnurt-erp
          </span>
          <span className="hidden text-sidebar-muted sm:inline">|</span>
          <span className="hidden text-[12px] text-sidebar-text sm:inline">
            {t.companySub}
          </span>
        </div>

        <button
          type="button"
          onClick={toggleLocale}
          className="inline-flex h-[30px] items-center gap-1.5 rounded-[4px] border border-sidebar-border bg-sidebar-hover px-2.5 text-[11px] font-medium text-white hover:bg-sidebar-active"
        >
          <Globe className="h-3.5 w-3.5" strokeWidth={1.7} />
          <span className="font-mono">{locale.toUpperCase()}</span>
        </button>
      </header>

      <main className="flex flex-1 items-center justify-center p-4">
        <div className="w-full max-w-[400px] overflow-hidden rounded-[6px] border border-border-strong bg-surface">
          <div className="h-[3px] w-full bg-brand" />
          <div className="border-b border-border px-6 py-4">
            <h1 className="text-[18px] font-semibold tracking-tight text-ink">
              {t.loginHeading}
            </h1>
            <p className="mt-0.5 text-[12.5px] text-ink-secondary">{t.loginSub}</p>
          </div>

          <form onSubmit={handleSubmit} className="space-y-4 px-6 py-5" noValidate>
            {error && (
              <div className="flex items-start gap-2 rounded-[4px] border border-border-strong bg-surface-muted px-3 py-2 text-[12px] text-ink">
                <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-status-warning" strokeWidth={1.8} />
                <span>{error}</span>
              </div>
            )}

            <div className="space-y-1">
              <label htmlFor="login-email" className="block text-[12px] font-medium text-ink">
                {t.email}
              </label>
              <input
                id="login-email"
                type="email"
                autoComplete="username"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="name@gnurt-erp.local"
                className="h-[36px] w-full rounded-[4px] border border-border-strong bg-surface px-3 text-[13px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none focus:ring-1 focus:ring-brand/30"
              />
            </div>

            <div className="space-y-1">
              <label htmlFor="login-password" className="block text-[12px] font-medium text-ink">
                {t.password}
              </label>
              <div className="relative">
                <input
                  id="login-password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••"
                  className="h-[36px] w-full rounded-[4px] border border-border-strong bg-surface pl-3 pr-9 text-[13px] text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none focus:ring-1 focus:ring-brand/30"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  className="absolute right-2 top-1/2 -translate-y-1/2 rounded-[2px] p-1 text-ink-muted hover:text-ink"
                >
                  {showPassword ? (
                    <EyeOff className="h-3.5 w-3.5" strokeWidth={1.7} />
                  ) : (
                    <Eye className="h-3.5 w-3.5" strokeWidth={1.7} />
                  )}
                </button>
              </div>
            </div>

            <Button type="submit" variant="primary" size="md" loading={submitting} className="w-full">
              {t.signIn}
            </Button>
          </form>

          <div className="border-t border-border bg-surface-muted/70 px-6 py-3 text-[11px] text-ink-muted">
            {t.loginNotice}
          </div>
        </div>
      </main>
    </div>
  )
}
