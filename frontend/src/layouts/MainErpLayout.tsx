import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  AlertTriangle,
  Bell,
  Building2,
  Check,
  ChevronDown,
  ChevronRight,
  ClipboardCheck,
  Globe,
  LogIn,
  LogOut,
  PanelLeftClose,
  PanelLeftOpen,
  Receipt,
  Search,
  Settings,
  User as UserIcon,
} from 'lucide-react'
import { reportingApi } from '@/api/reportingApi'
import { CommandPalette, SlideOverDrawer } from '@/components/erp'
import { NAV_GROUPS } from '@/config/navigation'
import { translateNav, UI_TEXT } from '@/i18n/messages'
import { translateRoleName } from '@/i18n/referenceVi'
import { useAuthStore } from '@/stores/authStore'
import { useBranchStore, type BranchScope } from '@/stores/branchStore'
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

const STORAGE_GROUPS_KEY = 'gnurt-erp-nav-collapsed'

function loadCollapsedGroups(): Record<string, boolean> {
  try {
    if (typeof window === 'undefined') return {}
    const raw = window.localStorage.getItem(STORAGE_GROUPS_KEY)
    return raw ? (JSON.parse(raw) as Record<string, boolean>) : {}
  } catch {
    return {}
  }
}

function BrandMark({ size = 28 }: { size?: number }) {
  return (
    <div
      style={{ width: size, height: size }}
      className="flex shrink-0 items-center justify-center rounded-[5px] bg-gradient-to-br from-[#3b82f6] via-[#2563eb] to-[#1d4e89] shadow-[inset_0_1px_0_rgba(255,255,255,0.28)]"
    >
      <svg
        width={Math.round(size * 0.6)}
        height={Math.round(size * 0.6)}
        viewBox="0 0 24 24"
        fill="none"
        stroke="white"
        strokeWidth="2.1"
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
      >
        <path d="M12 2L3 7l9 5 9-5-9-5z" />
        <path d="M3 12l9 5 9-5" />
        <path d="M3 17l9 5 9-5" />
      </svg>
    </div>
  )
}

export function MainErpLayout() {
  const [collapsed, setCollapsed] = useState(false)
  const [collapsedGroups, setCollapsedGroups] = useState<Record<string, boolean>>(loadCollapsedGroups)
  const [paletteOpen, setPaletteOpen] = useState(false)
  const [branchMenuOpen, setBranchMenuOpen] = useState(false)
  const [userMenuOpen, setUserMenuOpen] = useState(false)
  const [notifDrawerOpen, setNotifDrawerOpen] = useState(false)
  const activeBranch = useBranchStore((s) => s.branchScope)
  const setActiveBranch = useBranchStore((s) => s.setBranchScope)

  const branchRef = useRef<HTMLDivElement>(null)
  const userRef = useRef<HTMLDivElement>(null)

  const location = useLocation()
  const navigate = useNavigate()
  const { user, clearSession, hasPermission } = useAuthStore()
  const { locale, toggleLocale } = useLocaleStore()
  const t = UI_TEXT[locale]
  const isVi = locale === 'vi'

  // Live alerts summary for Bell badge, Approvals sidebar counter & Notifications Drawer
  const alertsQuery = useQuery({
    queryKey: ['reporting', 'dashboard', 'summary', activeBranch],
    queryFn: () => reportingApi.getDashboardSummary(activeBranch),
    enabled: Boolean(user),
    retry: false,
    staleTime: 60_000,
  })
  const alertSummary = alertsQuery.data
  const pendingApprovals = alertSummary?.pendingApprovalsCount ?? 0
  const lowStockCount = alertSummary?.lowStockCount ?? 0
  const overdueArCount = alertSummary?.overdueArCount ?? 0
  const totalAlertCount = pendingApprovals + lowStockCount + overdueArCount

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

  // Auto-expand the group containing the active route
  useEffect(() => {
    const activeGroup = visibleGroups.find((g) =>
      g.items.some(
        (item) =>
          location.pathname === item.path ||
          (item.path !== '/dashboard' && location.pathname.startsWith(`${item.path}/`)),
      ),
    )
    if (activeGroup && collapsedGroups[activeGroup.title]) {
      setCollapsedGroups((prev) => {
        const next = { ...prev, [activeGroup.title]: false }
        try {
          window.localStorage.setItem(STORAGE_GROUPS_KEY, JSON.stringify(next))
        } catch {
          // ignore
        }
        return next
      })
    }
  }, [location.pathname, visibleGroups])

  const toggleGroup = (title: string) => {
    setCollapsedGroups((prev) => {
      const next = { ...prev, [title]: !prev[title] }
      try {
        window.localStorage.setItem(STORAGE_GROUPS_KEY, JSON.stringify(next))
      } catch {
        // ignore
      }
      return next
    })
  }

  const userInitials = useMemo(() => {
    const name = user?.fullName?.trim()
    if (!name) return 'G'
    const parts = name.split(/\s+/)
    return parts.length >= 2
      ? `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase()
      : name.slice(0, 2).toUpperCase()
  }, [user?.fullName])

  const breadcrumbs = buildBreadcrumb(location.pathname)
  const currentBranchMeta =
    BRANCHES.find((b) => b.code === activeBranch) ?? BRANCHES[1]

  return (
    <div className="flex h-screen w-full overflow-x-hidden bg-canvas text-ink">
      {/* Rich Deep-Navy Enterprise Sidebar */}
      <aside
        className={cn(
          'flex h-full shrink-0 flex-col border-r border-sidebar-border bg-sidebar text-sidebar-text transition-[width] duration-150',
          collapsed ? 'w-[60px]' : 'w-[252px]',
        )}
      >
        <Link
          to="/dashboard"
          className="flex h-[54px] shrink-0 items-center gap-2.5 border-b border-sidebar-border px-3.5 transition-colors hover:bg-sidebar-hover/40"
        >
          <BrandMark size={30} />
          {!collapsed && (
            <div className="min-w-0">
              <div className="truncate text-[14px] font-semibold tracking-tight text-white">
                gnurt-erp
              </div>
              <div className="truncate text-[11px] text-sidebar-muted">
                {t.companySub}
              </div>
            </div>
          )}
        </Link>

        <nav className="erp-sidebar-scroll flex-1 overflow-y-auto px-2 py-2.5">
          {visibleGroups.map((group) => {
            const groupHasActive = group.items.some(
              (item) =>
                location.pathname === item.path ||
                (item.path !== '/dashboard' &&
                  location.pathname.startsWith(`${item.path}/`)),
            )
            const isGroupCollapsed = !collapsed && Boolean(collapsedGroups[group.title])

            return (
              <div
                key={group.title}
                className="mb-1.5 border-b border-sidebar-border/40 pb-1.5 last:mb-0 last:border-b-0 last:pb-0"
              >
                {!collapsed && (
                  <button
                    type="button"
                    onClick={() => toggleGroup(group.title)}
                    className={cn(
                      'group flex h-[28px] w-full items-center justify-between gap-2 rounded-[4px] px-2 text-left text-[10.5px] font-semibold uppercase tracking-wider transition-colors hover:bg-sidebar-hover/60 hover:text-white',
                      groupHasActive ? 'text-[#93c5fd]' : 'text-sidebar-muted',
                    )}
                    aria-expanded={!isGroupCollapsed}
                  >
                    <span className="flex min-w-0 items-center gap-1.5 truncate">
                      {groupHasActive && isGroupCollapsed && (
                        <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-brand-bright" />
                      )}
                      <span className="truncate">{translateNav(group.title, locale)}</span>
                    </span>
                    <ChevronDown
                      className={cn(
                        'h-3.5 w-3.5 shrink-0 opacity-70 transition-transform duration-150 group-hover:opacity-100',
                        isGroupCollapsed && '-rotate-90',
                      )}
                      strokeWidth={2}
                    />
                  </button>
                )}

                {!isGroupCollapsed && (
                  <div className={cn('space-y-0.5', !collapsed && 'mt-0.5')}>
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
                            'relative flex h-[33px] items-center gap-2.5 rounded-[4px] px-2.5 text-[12.5px] transition-colors',
                            collapsed ? 'justify-center px-0' : 'pl-3',
                            isActive
                              ? 'bg-sidebar-active font-medium text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.06)]'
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
                          {!collapsed && <span className="min-w-0 flex-1 truncate">{label}</span>}
                          {!collapsed && item.path === '/approvals' && pendingApprovals > 0 && (
                            <span className="inline-flex h-[18px] min-w-[18px] shrink-0 items-center justify-center rounded-[3px] bg-[#b45309] px-1 text-[10px] font-semibold tabular-nums text-white">
                              {pendingApprovals}
                            </span>
                          )}
                        </Link>
                      )
                    })}
                  </div>
                )}
              </div>
            )
          })}
        </nav>

        {/* Sidebar Footer: User summary + dedicated Sign Out + Collapse */}
        <div className="space-y-1.5 border-t border-sidebar-border bg-[#0b1829]/60 p-2">
          {!collapsed && user && (
            <div className="flex items-center gap-2.5 rounded-[4px] border border-sidebar-border/60 bg-sidebar-hover/40 px-2.5 py-2">
              <div className="flex h-7 w-7 shrink-0 items-center justify-center rounded-[4px] bg-brand-bright/25 text-[11px] font-semibold text-[#bfdbfe]">
                {userInitials}
              </div>
              <div className="min-w-0 flex-1 leading-tight">
                <div className="truncate text-[12px] font-medium text-white">
                  {translateRoleName(null, user.fullName, locale)}
                </div>
                <div className="truncate text-[10.5px] text-sidebar-muted">
                  {user.roles[0]
                    ? translateRoleName(user.roles[0], user.roles[0], locale)
                    : user.email}
                </div>
              </div>
            </div>
          )}

          <button
            type="button"
            onClick={() => {
              clearSession()
              navigate('/login', { replace: true })
            }}
            title={collapsed ? (isVi ? 'Đăng xuất' : 'Sign out') : undefined}
            className={cn(
              'flex h-[32px] w-full items-center gap-2 rounded-[4px] px-2.5 text-[12px] font-medium text-[#fca5a5] transition-colors hover:bg-[#7f1d1d]/35 hover:text-[#fecaca]',
              collapsed && 'justify-center px-0',
            )}
            aria-label={isVi ? 'Đăng xuất' : 'Sign out'}
          >
            <LogOut className="h-[15px] w-[15px] shrink-0" strokeWidth={1.7} />
            {!collapsed && <span>{isVi ? 'Đăng xuất' : 'Sign out'}</span>}
          </button>

          <button
            type="button"
            onClick={() => setCollapsed((prev) => !prev)}
            className={cn(
              'flex h-[30px] w-full items-center gap-2 rounded-[4px] px-2.5 text-[11.5px] text-sidebar-muted transition-colors hover:bg-sidebar-hover hover:text-white',
              collapsed && 'justify-center px-0',
            )}
            aria-label={
              collapsed
                ? isVi
                  ? 'Mở rộng thanh bên'
                  : 'Expand sidebar'
                : isVi
                  ? 'Thu gọn thanh bên'
                  : 'Collapse sidebar'
            }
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
                          setActiveBranch(branch.code as BranchScope)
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
              {totalAlertCount > 0 && (
                <span className="absolute -right-1 -top-1 flex h-[16px] min-w-[16px] items-center justify-center rounded-full bg-[#b91c1c] px-1 text-[9.5px] font-semibold tabular-nums text-white shadow-sm">
                  {totalAlertCount > 99 ? '99+' : totalAlertCount}
                </span>
              )}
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
                    {user?.fullName
                      ? translateRoleName(null, user.fullName, locale)
                      : t.previewSession}
                  </div>
                  <div className="truncate text-[10.5px] text-ink-muted">
                    {user?.roles[0]
                      ? translateRoleName(user.roles[0], user.roles[0], locale)
                      : isVi
                        ? 'Xem thử'
                        : 'Demo'}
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

      {/* Slide-out Notifications Panel (live data from dashboard summary!) */}
      <SlideOverDrawer
        open={notifDrawerOpen}
        title={isVi ? 'Thông báo & nhắc việc' : 'Notifications & Reminders'}
        subtitle={
          totalAlertCount > 0
            ? isVi
              ? `${totalAlertCount} mục cần chú ý`
              : `${totalAlertCount} items need attention`
            : isVi
              ? 'Hệ thống đang ổn định'
              : 'All clear'
        }
        size="sm"
        onClose={() => setNotifDrawerOpen(false)}
      >
        <div className="space-y-2.5">
          <Link
            to="/approvals"
            onClick={() => setNotifDrawerOpen(false)}
            className="flex items-center justify-between gap-3 rounded-[5px] border border-border bg-surface px-3.5 py-3 transition-colors hover:border-[#fcd34d] hover:bg-[#fffbeb]"
          >
            <div className="flex min-w-0 items-center gap-2.5">
              <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-[4px] bg-[#fef3c7] text-[#b45309]">
                <ClipboardCheck className="h-4 w-4" strokeWidth={1.8} />
              </div>
              <div className="min-w-0">
                <div className="text-[12.5px] font-medium text-ink">
                  {isVi ? 'Chứng từ chờ phê duyệt' : 'Pending Approvals'}
                </div>
                <div className="text-[11.5px] text-ink-muted">
                  {pendingApprovals > 0
                    ? isVi
                      ? `${pendingApprovals} hồ sơ cần duyệt ngay`
                      : `${pendingApprovals} documents awaiting decision`
                    : isVi
                      ? 'Không có hồ sơ chờ duyệt'
                      : 'Nothing pending'}
                </div>
              </div>
            </div>
            <span className="text-[15px] font-semibold tabular-nums text-[#b45309]">
              {pendingApprovals}
            </span>
          </Link>

          <Link
            to="/inventory/balances"
            onClick={() => setNotifDrawerOpen(false)}
            className="flex items-center justify-between gap-3 rounded-[5px] border border-border bg-surface px-3.5 py-3 transition-colors hover:border-[#fca5a5] hover:bg-[#fef2f2]"
          >
            <div className="flex min-w-0 items-center gap-2.5">
              <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-[4px] bg-[#fee2e2] text-[#b91c1c]">
                <AlertTriangle className="h-4 w-4" strokeWidth={1.8} />
              </div>
              <div className="min-w-0">
                <div className="text-[12.5px] font-medium text-ink">
                  {isVi ? 'Cảnh báo tồn kho thấp' : 'Low Stock Alerts'}
                </div>
                <div className="text-[11.5px] text-ink-muted">
                  {lowStockCount > 0
                    ? isVi
                      ? `${lowStockCount} mặt hàng dưới định mức`
                      : `${lowStockCount} SKUs below minimum`
                    : isVi
                      ? 'Tồn kho an toàn'
                      : 'Stock levels healthy'}
                </div>
              </div>
            </div>
            <span className="text-[15px] font-semibold tabular-nums text-[#b91c1c]">
              {lowStockCount}
            </span>
          </Link>

          <Link
            to="/sales/invoices"
            onClick={() => setNotifDrawerOpen(false)}
            className="flex items-center justify-between gap-3 rounded-[5px] border border-border bg-surface px-3.5 py-3 transition-colors hover:border-[#bfdbfe] hover:bg-[#eff6ff]"
          >
            <div className="flex min-w-0 items-center gap-2.5">
              <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-[4px] bg-[#dbeafe] text-[#1d4ed8]">
                <Receipt className="h-4 w-4" strokeWidth={1.8} />
              </div>
              <div className="min-w-0">
                <div className="text-[12.5px] font-medium text-ink">
                  {isVi ? 'Hóa đơn bán quá hạn' : 'Overdue Sales Invoices'}
                </div>
                <div className="text-[11.5px] text-ink-muted">
                  {overdueArCount > 0
                    ? isVi
                      ? `${overdueArCount} hóa đơn cần nhắc thu nợ`
                      : `${overdueArCount} invoices past due`
                    : isVi
                      ? 'Không có hóa đơn quá hạn'
                      : 'All receivables current'}
                </div>
              </div>
            </div>
            <span className="text-[15px] font-semibold tabular-nums text-[#1d4ed8]">
              {overdueArCount}
            </span>
          </Link>

          {alertSummary && alertSummary.lowStockAlerts.length > 0 && (
            <div className="pt-2">
              <div className="mb-1.5 text-[10.5px] font-semibold uppercase tracking-wider text-ink-muted">
                {isVi ? 'Sản phẩm sắp hết hàng' : 'Critical SKUs'}
              </div>
              <div className="divide-y divide-border overflow-hidden rounded-[5px] border border-border bg-surface">
                {alertSummary.lowStockAlerts.slice(0, 4).map((item) => (
                  <div key={item.id} className="flex items-center justify-between gap-2 px-3 py-2 text-[12px]">
                    <div className="min-w-0">
                      <div className="truncate font-medium text-ink">{item.productName}</div>
                      <div className="text-[11px] text-ink-muted">
                        {item.warehouseCode} · {item.sku}
                      </div>
                    </div>
                    <span className="shrink-0 font-semibold tabular-nums text-[#b91c1c]">
                      {Number(item.availableQty)}/{Number(item.minStockLevel)}
                    </span>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      </SlideOverDrawer>
    </div>
  )
}
