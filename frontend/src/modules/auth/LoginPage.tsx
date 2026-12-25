import { useState, type FormEvent } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { AlertCircle, Eye, EyeOff, Globe, ShieldCheck } from 'lucide-react'
import { authApi } from '@/api/authApi'
import { extractApiErrorMessage } from '@/api/http'
import { Button } from '@/components/ui/Button'
import { UI_TEXT } from '@/i18n/messages'
import { useAuthStore } from '@/stores/authStore'
import { useLocaleStore } from '@/stores/localeStore'

const DEMO_ACCOUNTS = [
  { roleVi: 'Quản trị', roleEn: 'Admin', email: 'admin@gnurt-erp.local', pw: 'Admin@123456' },
  { roleVi: 'Giám đốc', roleEn: 'Director', email: 'director@gnurt-erp.local', pw: 'Erp@123456' },
  { roleVi: 'Kế toán', roleEn: 'Accountant', email: 'accountant@gnurt-erp.local', pw: 'Erp@123456' },
  { roleVi: 'Kinh doanh', roleEn: 'Sales', email: 'sales@gnurt-erp.local', pw: 'Erp@123456' },
  { roleVi: 'Mua hàng', roleEn: 'Purchasing', email: 'purchasing@gnurt-erp.local', pw: 'Erp@123456' },
  { roleVi: 'Thủ kho', roleEn: 'Warehouse', email: 'warehouse@gnurt-erp.local', pw: 'Erp@123456' },
]

export function LoginPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const setSession = useAuthStore((state) => state.setSession)
  const { locale, toggleLocale } = useLocaleStore()
  const t = UI_TEXT[locale]
  const isVi = locale === 'vi'

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const returnTo = (location.state as { from?: string } | null)?.from ?? '/dashboard'

  const doLogin = async (targetEmail: string, targetPassword: string) => {
    setSubmitting(true)
    setError(null)
    try {
      const result = await authApi.login({
        email: targetEmail.trim(),
        password: targetPassword,
      })
      setSession(result.accessToken, result.refreshToken, result.user)
      navigate(returnTo, { replace: true })
    } catch (err) {
      const parsed = extractApiErrorMessage(err)
      setError(parsed.code === 'NETWORK_ERROR' ? t.apiOfflineTitle : parsed.message)
    } finally {
      setSubmitting(false)
    }
  }

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    if (!email.trim() || !password) {
      setError(t.loginMissing)
      return
    }
    await doLogin(email, password)
  }

  return (
    <div className="flex min-h-screen w-full flex-col bg-canvas text-ink lg:flex-row">
      {/* Left: Crisp Deep-Navy Corporate Architecture Panel */}
      <aside className="relative flex flex-col justify-between bg-sidebar px-8 py-8 text-white lg:w-[44%] lg:px-12 lg:py-10">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-[5px] bg-gradient-to-br from-[#3b82f6] via-[#2563eb] to-[#1d4e89] shadow-[inset_0_1px_0_rgba(255,255,255,0.28)]">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="white" strokeWidth="2.1" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                <path d="M12 2L3 7l9 5 9-5-9-5z" />
                <path d="M3 12l9 5 9-5" />
                <path d="M3 17l9 5 9-5" />
              </svg>
            </div>
            <div>
              <div className="text-[15px] font-semibold leading-tight tracking-tight text-white">
                gnurt-erp
              </div>
              <div className="text-[11px] text-sidebar-muted">{t.companySub}</div>
            </div>
          </div>

          <button
            type="button"
            onClick={toggleLocale}
            className="inline-flex h-[30px] items-center gap-1.5 rounded-[4px] border border-sidebar-border bg-sidebar-hover px-2.5 text-[11px] font-medium text-white transition-colors hover:bg-sidebar-active lg:hidden"
          >
            <Globe className="h-3.5 w-3.5" strokeWidth={1.7} />
            <span>{locale.toUpperCase()}</span>
          </button>
        </div>

        <div className="my-10 space-y-6 lg:my-0">
          <div className="space-y-2.5">
            <h2 className="text-[24px] font-semibold leading-tight tracking-tight text-white lg:text-[28px]">
              {isVi
                ? 'Hệ thống hoạch định nguồn lực doanh nghiệp'
                : 'Enterprise Operations & Accounting Console'}
            </h2>
            <p className="max-w-[400px] text-[13.5px] leading-relaxed text-sidebar-text">
              {isVi
                ? 'Quản lý tập trung chuỗi cung ứng mua hàng, bán hàng, tồn kho bình quân gia quyền, kế toán kép và nhân sự trên hai chi nhánh TP. Hồ Chí Minh và Hà Nội.'
                : 'Unified purchasing, sales, moving-average inventory, double-entry accounting, and payroll across Ho Chi Minh City and Hanoi branches.'}
            </p>
          </div>

          <div className="grid max-w-[420px] grid-cols-2 gap-3 border-t border-sidebar-border pt-6">
            <div className="rounded-[5px] border border-sidebar-border/70 bg-sidebar-hover/40 px-3.5 py-2.5">
              <div className="text-[18px] font-semibold tabular-nums text-white">8</div>
              <div className="text-[11.5px] text-sidebar-muted">
                {isVi ? 'Phân hệ nghiệp vụ' : 'Core Modules'}
              </div>
            </div>
            <div className="rounded-[5px] border border-sidebar-border/70 bg-sidebar-hover/40 px-3.5 py-2.5">
              <div className="text-[18px] font-semibold tabular-nums text-white">29</div>
              <div className="text-[11.5px] text-sidebar-muted">
                {isVi ? 'Màn hình vận hành' : 'Operational Screens'}
              </div>
            </div>
            <div className="rounded-[5px] border border-sidebar-border/70 bg-sidebar-hover/40 px-3.5 py-2.5">
              <div className="text-[18px] font-semibold tabular-nums text-white">7</div>
              <div className="text-[11.5px] text-sidebar-muted">
                {isVi ? 'Vai trò phân quyền' : 'RBAC Roles'}
              </div>
            </div>
            <div className="rounded-[5px] border border-sidebar-border/70 bg-sidebar-hover/40 px-3.5 py-2.5">
              <div className="text-[18px] font-semibold tabular-nums text-white">3</div>
              <div className="text-[11.5px] text-sidebar-muted">
                {isVi ? 'Kho vận toàn quốc' : 'Active Warehouses'}
              </div>
            </div>
          </div>
        </div>

        <div className="flex items-center gap-2 text-[11.5px] text-sidebar-muted">
          <ShieldCheck className="h-3.5 w-3.5 shrink-0 text-[#60a5fa]" strokeWidth={1.8} />
          <span>
            {isVi
              ? 'Xác thực JWT xoay vòng · Nhật ký kiểm toán bất biến'
              : 'Rotating JWT sessions · Immutable audit trail'}
          </span>
        </div>
      </aside>

      {/* Right: Clean Enterprise Sign-in Surface */}
      <main className="relative flex flex-1 flex-col items-center justify-center p-6 lg:p-12">
        <button
          type="button"
          onClick={toggleLocale}
          className="absolute right-6 top-6 hidden h-[30px] items-center gap-1.5 rounded-[4px] border border-border-strong bg-surface px-2.5 text-[11.5px] font-medium text-ink-secondary transition-colors hover:border-brand/40 hover:bg-brand-subtle hover:text-brand lg:inline-flex"
        >
          <Globe className="h-3.5 w-3.5" strokeWidth={1.7} />
          <span>{locale.toUpperCase()}</span>
        </button>

        <div className="w-full max-w-[408px] space-y-5">
          <div className="overflow-hidden rounded-[6px] border border-border-strong bg-surface shadow-[0_2px_10px_rgba(15,23,42,0.04)]">
            <div className="h-[3px] w-full bg-brand" />
            <div className="border-b border-border px-6 py-4">
              <h1 className="text-[19px] font-semibold tracking-tight text-ink">
                {t.loginHeading}
              </h1>
              <p className="mt-0.5 text-[12.5px] text-ink-secondary">{t.loginSub}</p>
            </div>

            <form onSubmit={handleSubmit} className="space-y-4 px-6 py-5" noValidate>
              {error && (
                <div className="flex items-start gap-2 rounded-[4px] border border-[#fecaca] bg-[#fef2f2] px-3 py-2 text-[12px] text-[#991b1b]">
                  <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" strokeWidth={1.8} />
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
                    aria-label={isVi ? 'Hiện/ẩn mật khẩu' : 'Toggle password'}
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

          {/* 1-Click Demo Role Switcher */}
          <div className="rounded-[6px] border border-border bg-surface px-4 py-3">
            <div className="mb-2 text-[10.5px] font-semibold uppercase tracking-wider text-ink-muted">
              {isVi ? 'Tài khoản dùng thử (bấm để đăng nhập nhanh)' : 'Quick Demo Accounts (click to fill & sign in)'}
            </div>
            <div className="grid grid-cols-3 gap-1.5">
              {DEMO_ACCOUNTS.map((acc) => (
                <button
                  key={acc.email}
                  type="button"
                  disabled={submitting}
                  onClick={() => {
                    setEmail(acc.email)
                    setPassword(acc.pw)
                    void doLogin(acc.email, acc.pw)
                  }}
                  className="rounded-[4px] border border-border bg-surface-muted/60 px-2 py-1.5 text-center text-[11.5px] font-medium text-ink transition-colors hover:border-brand/50 hover:bg-brand-subtle hover:text-brand disabled:opacity-50"
                >
                  {isVi ? acc.roleVi : acc.roleEn}
                </button>
              ))}
            </div>
          </div>
        </div>
      </main>
    </div>
  )
}
