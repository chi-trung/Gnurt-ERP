import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom'
import {
  Bell,
  Building2,
  Check,
  ChevronDown,
  ChevronRight,
  Globe,
  LogIn,
  LogOut,
  PanelLeftClose,
  PanelLeftOpen,
  Search,
  Settings,
  User as UserIcon,
} from 'lucide-react'
import { CommandPalette, SlideOverDrawer } from '@/components/erp'
import { NAV_GROUPS } from '@/config/navigation'
import { translateNav, UI_TEXT } from '@/i18n/messages'
import { useAuthStore } from '@/stores/authStore'
import { useLocaleStore } from '@/stores/localeStore'
import { cn } from '@/lib/utils'

function buildBreadcrumb(pathname: string): string[] {
  const segments = pathname.split('/').filter(Boolean)
  if (segments.length === 0) return ['Dashboard']
  return segments.map((seg) =>
    seg.replace(/-/g, ' ').replace(/\b\w/g, (ch) => ch.toUpperCase()),
  )
}

const BRANCHES = [
  { code: 'ALL', labelVi: 'Tất cả chi nhánh', labelEn: 'All Branches' },
  { code: 'BR-HCM', labelVi: 'TP.HCM (2 kho)', labelEn: 'Ho Chi Minh (2 WH)' },
  { code: 'BR-HN', labelVi: 'Hà Nội (1 kho)', labelEn: 'Hanoi (1 WH)' },
]

export function MainErpLayout() {
  const [collapsed, setCollapsed] = useState(false)
  const [paletteOpen, setPaletteOpen] = useState(false)
  const [branchMenuOpen, setBranchMenuOpen] = useState(false)
  const [userMenuOpen, setUserMenuOpen] = useState(false)
  const [notifDrawerOpen, setNotifDrawerOpen] = useState(false)
  const [activeBranch, setActiveBranch] = useState('BR-HCM')

  const branchRef = useRef<HTMLDivElement>(null)
  const userRef = useRef<HTMLDivElement>(null)

  const location = useLocation()
  const navigate = useNavigate()
  const { user, clearSession, hasPermission } = useAuthStore()
  const { locale, toggleLocale } = useLocaleStore()
  const t = UI_TEXT[locale]
  const isVi = locale === 'vi'

  // Global Ctrl+K shortcut for Command Palette
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault()
        setPaletteOpen((prev) => !prev)
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [])

  // Close dropdown popovers on outside click
  useEffect(() => {
    const onClick = (e: MouseEvent) => {
      if (branchRef.current && !branchRef.current.contains(e.target as Node)) {
        setBranchMenuOpen(false)
      }
      if (userRef.current && !userRef.current.contains(e.target as Node)) {
        setUserMenuOpen(false)
      }
    }
    document.addEventListener('mousedown', onClick)
    return () => document.removeEventListener('mousedown', onClick)
  }, [])

  const visibleGroups = useMemo(() => {
    if (!user) return NAV_GROUPS
    return NAV_GROUPS.map((group) => ({
      ...group,
      items: group.items.filter((item) => hasPermission(item.permission)),
    })).filter((group) => group.items.length > 0)
  }, [user, hasPermission])

  const breadcrumbs = buildBreadcrumb(location.pathname)
  const currentBranchMeta =
    BRANCHES.find((b) => b.code === activeBranch) ?? BRANCHES[1]

  return (
    <div className="flex h-screen w-full overflow-x-hidden bg-canvas text-ink">
      {/* Rich Deep-Navy Enterprise Sidebar */}
      <aside
        className={cn(
          'flex h-full shrink-0 flex-col border-r border-sidebar-border bg-sidebar text-sidebar-text transition-[width] duration-150',
          collapsed ? 'w-[60px]' : 'w-[248px]',
        )}
      >
        <div className="flex h-[52px] shrink-0 items-center gap-2.5 border-b border-sidebar-border px-3.5">
          <div className="flex h-7 w-7 shrink-0 items-center justify-center rounded-[4px] bg-brand-bright text-[11px] font-semibold text-white">
            GE
          </div>
          {!collapsed && (
            <div className="min-w-0">
              <div className="truncate text-[13.5px] font-semibold tracking-tight text-white">
                gnurt-erp
              </div>
              <div className="truncate text-[11px] text-sidebar-muted">
                {t.companySub}
              </div>
            </div>
          )}
        </div>

        <nav className="erp-sidebar-scroll flex-1 overflow-y-auto px-2 py-3">
          {visibleGroups.map((group) => (
            <div key={group.title} className="mb-3.5 last:mb-0">
              {!collapsed && (
                <div className="mb-1.5 px-2.5 text-[10px] font-semibold uppercase tracking-wider text-sidebar-muted">
                  {translateNav(group.title, locale)}
                </div>
              )}
              <div className="space-y-0.5">
                {group.items.map((item) => {
                  const Icon = item.icon
                  const isActive =
                    location.pathname === item.path ||
                    (item.path !== '/dashboard' &&
                      location.pathname.startsWith(`${item.path}/`))
                  const label = translateNav(item.label, locale)

                  return (
                    <Link
                      key={item.path}
                      to={item.path}
                      title={collapsed ? label : undefined}
                      className={cn(
                        'relative flex h-[34px] items-center gap-2.5 rounded-[4px] px-2.5 text-[12.5px] transition-colors',
                        collapsed && 'justify-center px-0',
                        isActive
                          ? 'bg-sidebar-active font-medium text-white'
                          : 'text-sidebar-text hover:bg-sidebar-hover hover:text-white',
                      )}
                    >
                      {isActive && (
                        <span className="absolute bottom-1.5 left-0 top-1.5 w-[3px] rounded-r-[2px] bg-brand-bright" />
                      )}
                      <Icon
                        className={cn(
                          'h-[15px] w-[15px] shrink-0',
                          isActive ? 'text-[#93c5fd]' : 'text-sidebar-muted',
                        )}
                        strokeWidth={1.7}
                      />
                      {!collapsed && <span className="truncate">{label}</span>}
                    </Link>
                  )
                })}
              </div>
            </div>
          ))}
        </nav>

        <div className="border-t border-sidebar-border p-2">
          <button
            type="button"
            onClick={() => setCollapsed((prev) => !prev)}
            className={cn(
              'flex h-[32px] w-full items-center gap-2 rounded-[4px] px-2.5 text-[12px] text-sidebar-text hover:bg-sidebar-hover hover:text-white',
              collapsed && 'justify-center px-0',
            )}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          >
            {collapsed ? (
              <PanelLeftOpen className="h-[15px] w-[15px]" strokeWidth={1.6} />
            ) : (
              <>
                <PanelLeftClose className="h-[15px] w-[15px]" strokeWidth={1.6} />
                <span>{t.collapse}</span>
              </>
            )}
          </button>
        </div>
      </aside>

      {/* Main Column */}
      <div className="flex min-w-0 flex-1 flex-col overflow-hidden">
        <header className="flex h-[52px] shrink-0 items-center justify-between gap-4 border-b border-border bg-surface px-5">
          {/* Breadcrumb */}
          <div className="flex min-w-0 items-center gap-1.5 text-[13px]">
            {breadcrumbs.map((crumb, idx) => (
              <span key={`${crumb}-${idx}`} className="flex min-w-0 items-center gap-1.5">
                {idx > 0 && (
                  <ChevronRight className="h-3.5 w-3.5 shrink-0 text-ink-muted" strokeWidth={1.6} />
                )}
                <span
                  className={cn(
                    'truncate',
                    idx === breadcrumbs.length - 1
                      ? 'font-semibold text-ink'
                      : 'text-ink-muted',
                  )}
                >
                  {translateNav(crumb, locale)}
                </span>
              </span>
            ))}
          </div>

          {/* Interactive Right Toolbar */}
          <div className="flex shrink-0 items-center gap-2">
            {/* Quick Search (Ctrl+K) */}
            <button
              type="button"
              onClick={() => setPaletteOpen(true)}
              className="hidden h-[32px] items-center gap-2 rounded-[4px] border border-border bg-surface-muted px-3 text-[12px] text-ink-muted transition-colors hover:border-border-strong hover:text-ink sm:flex"
            >
              <Search className="h-3.5 w-3.5" strokeWidth={1.7} />
              <span>{t.quickSearch}</span>
              <kbd className="rounded-[2px] border border-border bg-surface px-1.5 text-[10px] text-ink-muted">
                Ctrl K
              </kbd>
            </button>

            {/* Interactive Branch Switcher Dropdown */}
            <div ref={branchRef} className="relative hidden md:block">
              <button
                type="button"
                onClick={() => setBranchMenuOpen((prev) => !prev)}
                className="inline-flex h-[32px] items-center gap-1.5 rounded-[4px] border border-border bg-surface px-2.5 text-[12px] font-medium text-ink transition-colors hover:border-border-strong hover:bg-surface-muted"
              >
                <span className="h-1.5 w-1.5 rounded-full bg-status-success" />
                <span>{isVi ? currentBranchMeta.labelVi : currentBranchMeta.labelEn}</span>
                <ChevronDown className="h-3.5 w-3.5 text-ink-muted" strokeWidth={1.7} />
              </button>

              {branchMenuOpen && (
                <div className="absolute right-0 top-[38px] z-40 w-[210px] overflow-hidden rounded-[6px] border border-border-strong bg-surface p-1 shadow-[0_8px_24px_rgba(15,23,42,0.12)]">
                  <div className="px-2.5 py-1.5 text-[10.5px] font-semibold uppercase tracking-wider text-ink-muted">
                    {isVi ? 'Chọn phạm vi chi nhánh' : 'Select branch scope'}
                  </div>
                  {BRANCHES.map((branch) => {
                    const selected = branch.code === activeBranch
                    return (
                      <button
                        key={branch.code}
                        type="button"
                        onClick={() => {
                          setActiveBranch(branch.code)
                          setBranchMenuOpen(false)
                        }}
                        className={cn(
                          'flex w-full items-center justify-between rounded-[4px] px-2.5 py-2 text-left text-[12.5px] transition-colors',
                          selected
                            ? 'bg-brand-subtle font-medium text-brand'
                            : 'text-ink hover:bg-surface-muted',
                        )}
                      >
                        <span className="flex items-center gap-2">
                          <Building2 className="h-3.5 w-3.5 opacity-70" strokeWidth={1.7} />
                          {isVi ? branch.labelVi : branch.labelEn}
                        </span>
                        {selected && <Check className="h-3.5 w-3.5" strokeWidth={2} />}
                      </button>
                    )
                  })}
                </div>
              )}
            </div>

            {/* Notification Drawer Trigger */}
            <button
              type="button"
              onClick={() => setNotifDrawerOpen(true)}
              title={isVi ? 'Thông báo & nhắc việc' : 'Notifications'}
              className="relative flex h-[32px] w-[32px] items-center justify-center rounded-[4px] border border-border bg-surface text-ink-secondary transition-colors hover:border-border-strong hover:bg-surface-muted hover:text-ink"
            >
              <Bell className="h-3.5 w-3.5" strokeWidth={1.8} />
            </button>

            {/* VI / EN Toggle */}
            <button
              type="button"
              onClick={toggleLocale}
              title={isVi ? 'Switch to English' : 'Chuyển sang Tiếng Việt'}
              className="inline-flex h-[32px] items-center gap-1.5 rounded-[4px] border border-border bg-surface px-2.5 text-[11.5px] font-medium text-ink-secondary transition-colors hover:border-brand/40 hover:bg-brand-subtle hover:text-brand"
            >
              <Globe className="h-3.5 w-3.5" strokeWidth={1.7} />
              <span>{locale.toUpperCase()}</span>
            </button>

            {/* User Profile Dropdown */}
            <div ref={userRef} className="relative border-l border-border pl-2">
              <button
                type="button"
                onClick={() => setUserMenuOpen((prev) => !prev)}
                className="flex items-center gap-2 rounded-[4px] px-1.5 py-1 transition-colors hover:bg-surface-muted"
              >
                <div className="flex h-7 w-7 items-center justify-center rounded-[4px] bg-brand-subtle text-brand">
                  <UserIcon className="h-3.5 w-3.5" strokeWidth={1.8} />
                </div>
                <div className="hidden max-w-[130px] text-left leading-tight lg:block">
                  <div className="truncate text-[12px] font-medium text-ink">
                    {user?.fullName ?? t.previewSession}
                  </div>
                  <div className="truncate text-[10.5px] text-ink-muted">
                    {user?.roles[0] ?? (isVi ? 'Xem thử' : 'Demo')}
                  </div>
                </div>
                <ChevronDown className="hidden h-3.5 w-3.5 text-ink-muted lg:block" strokeWidth={1.7} />
              </button>

              {userMenuOpen && (
                <div className="absolute right-0 top-[44px] z-40 w-[210px] overflow-hidden rounded-[6px] border border-border-strong bg-surface p-1 shadow-[0_8px_24px_rgba(15,23,42,0.12)]">
                  <button
                    type="button"
                    onClick={() => {
                      setUserMenuOpen(false)
                      navigate('/admin/users')
                    }}
                    className="flex w-full items-center gap-2 rounded-[4px] px-2.5 py-2 text-left text-[12.5px] text-ink hover:bg-surface-muted"
                  >
                    <Settings className="h-3.5 w-3.5 text-ink-muted" strokeWidth={1.7} />
                    {isVi ? 'Quản trị người dùng' : 'User Administration'}
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setUserMenuOpen(false)
                      toggleLocale()
                    }}
                    className="flex w-full items-center gap-2 rounded-[4px] px-2.5 py-2 text-left text-[12.5px] text-ink hover:bg-surface-muted"
                  >
                    <Globe className="h-3.5 w-3.5 text-ink-muted" strokeWidth={1.7} />
                    {isVi ? 'Đổi sang English' : 'Switch to Tiếng Việt'}
                  </button>
                  <div className="my-1 border-t border-border" />
                  {user ? (
                    <button
                      type="button"
                      onClick={() => {
                        setUserMenuOpen(false)
                        clearSession()
                        navigate('/login')
                      }}
                      className="flex w-full items-center gap-2 rounded-[4px] px-2.5 py-2 text-left text-[12.5px] text-status-danger hover:bg-[#fef2f2]"
                    >
                      <LogOut className="h-3.5 w-3.5" strokeWidth={1.7} />
                      {isVi ? 'Đăng xuất' : 'Sign out'}
                    </button>
                  ) : (
                    <button
                      type="button"
                      onClick={() => {
                        setUserMenuOpen(false)
                        navigate('/login')
                      }}
                      className="flex w-full items-center gap-2 rounded-[4px] px-2.5 py-2 text-left text-[12.5px] font-medium text-brand hover:bg-brand-subtle"
                    >
                      <LogIn className="h-3.5 w-3.5" strokeWidth={1.7} />
                      {isVi ? 'Đi tới trang đăng nhập' : 'Go to Sign In'}
                    </button>
                  )}
                </div>
              )}
            </div>
          </div>
        </header>

        {/* Scrollable Workspace Content */}
        <main className="erp-scroll min-w-0 flex-1 overflow-y-auto overflow-x-hidden p-4 lg:p-6">
          <Outlet />
        </main>
      </div>

      {/* Global Ctrl+K Command Palette */}
      <CommandPalette open={paletteOpen} onClose={() => setPaletteOpen(false)} />

      {/* Slide-out Notifications Panel */}
      <SlideOverDrawer
        open={notifDrawerOpen}
        title={isVi ? 'Thông báo & nhắc việc' : 'Notifications & Reminders'}
        subtitle={
          isVi
            ? 'Cập nhật tự động khi backend kết nối'
            : 'Updates live once backend is connected'
        }
        size="sm"
        onClose={() => setNotifDrawerOpen(false)}
      >
        <div className="space-y-3">
          <div className="rounded-[5px] border border-border bg-surface-muted/70 p-3.5 text-[12.5px] text-ink-secondary">
            {isVi
              ? 'Chưa có thông báo mới. Khi kết nối API, cảnh báo đơn chờ duyệt, tồn kho thấp và hóa đơn quá hạn sẽ hiển thị tại đây.'
              : 'No new notifications. Approval alerts, low stock, and overdue invoices appear here when connected.'}
          </div>
          <Link
            to="/approvals"
            onClick={() => setNotifDrawerOpen(false)}
            className="flex items-center justify-between rounded-[5px] border border-border bg-surface px-3.5 py-2.5 text-[12.5px] font-medium text-brand hover:bg-brand-subtle"
          >
            <span>{isVi ? 'Mở hộp thư phê duyệt' : 'Open Approvals Inbox'}</span>
            <ChevronRight className="h-4 w-4" />
          </Link>
        </div>
      </SlideOverDrawer>
    </div>
  )
}
