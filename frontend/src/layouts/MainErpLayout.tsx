import { useMemo, useState } from 'react'
import { Link, Outlet, useLocation } from 'react-router-dom'
import {
  ChevronRight,
  Globe,
  LogOut,
  PanelLeftClose,
  PanelLeftOpen,
  Search,
  User as UserIcon,
} from 'lucide-react'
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

export function MainErpLayout() {
  const [collapsed, setCollapsed] = useState(false)
  const location = useLocation()
  const { user, clearSession, hasPermission } = useAuthStore()
  const { locale, toggleLocale } = useLocaleStore()
  const t = UI_TEXT[locale]

  const visibleGroups = useMemo(() => {
    if (!user) return NAV_GROUPS
    return NAV_GROUPS.map((group) => ({
      ...group,
      items: group.items.filter((item) => hasPermission(item.permission)),
    })).filter((group) => group.items.length > 0)
  }, [user, hasPermission])

  const breadcrumbs = buildBreadcrumb(location.pathname)

  return (
    <div className="flex h-screen w-full overflow-x-hidden bg-canvas text-ink">
      {/* Rich Deep-Navy Enterprise Sidebar */}
      <aside
        className={cn(
          'flex h-full shrink-0 flex-col border-r border-sidebar-border bg-sidebar text-sidebar-text transition-[width] duration-150',
          collapsed ? 'w-[60px]' : 'w-[248px]',
        )}
      >
        {/* Brand Header */}
        <div className="flex h-[52px] shrink-0 items-center gap-2.5 border-b border-sidebar-border px-3.5">
          <div className="flex h-7 w-7 shrink-0 items-center justify-center rounded-[4px] bg-brand-bright font-mono text-[11px] font-semibold text-white">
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

        {/* Navigation Groups */}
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
                        <span className="absolute left-0 top-1.5 bottom-1.5 w-[3px] rounded-r-[2px] bg-brand-bright" />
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

        {/* Sidebar Footer */}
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
        {/* Crisp White Top Header Bar */}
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

          {/* Right Controls */}
          <div className="flex shrink-0 items-center gap-2">
            {/* Quick Search */}
            <button
              type="button"
              className="hidden h-[32px] items-center gap-2 rounded-[4px] border border-border bg-surface-muted px-3 text-[12px] text-ink-muted hover:border-border-strong hover:text-ink sm:flex"
            >
              <Search className="h-3.5 w-3.5" strokeWidth={1.7} />
              <span>{t.quickSearch}</span>
              <kbd className="rounded-[2px] border border-border bg-surface px-1.5 font-mono text-[10px] text-ink-muted">
                Ctrl K
              </kbd>
            </button>

            {/* VI / EN Language Switcher */}
            <button
              type="button"
              onClick={toggleLocale}
              title={locale === 'vi' ? 'Switch to English' : 'Chuyển sang Tiếng Việt'}
              className="inline-flex h-[32px] items-center gap-1.5 rounded-[4px] border border-border bg-surface px-2.5 text-[11.5px] font-medium text-ink-secondary transition-colors hover:border-brand/40 hover:bg-brand-subtle hover:text-brand"
            >
              <Globe className="h-3.5 w-3.5" strokeWidth={1.7} />
              <span className="font-mono">{locale.toUpperCase()}</span>
            </button>

            {/* Active Branch */}
            <div className="hidden h-[32px] items-center rounded-[4px] border border-border bg-surface px-2.5 text-[12px] text-ink-secondary md:flex">
              <span className="mr-1.5 h-1.5 w-1.5 rounded-full bg-status-success" />
              <span className="font-mono text-[11px] font-medium text-ink">
                {user?.branchCode ?? 'BR-HCM'}
              </span>
            </div>

            {/* User Profile */}
            <div className="flex items-center gap-2 border-l border-border pl-2.5">
              <div className="flex h-7 w-7 items-center justify-center rounded-[4px] bg-brand-subtle text-brand">
                <UserIcon className="h-3.5 w-3.5" strokeWidth={1.8} />
              </div>
              <div className="hidden max-w-[140px] leading-tight lg:block">
                <div className="truncate text-[12px] font-medium text-ink">
                  {user?.fullName ?? t.previewSession}
                </div>
                <div className="truncate font-mono text-[10px] text-ink-muted">
                  {user?.roles[0] ?? 'DEMO'}
                </div>
              </div>
              {user && (
                <button
                  type="button"
                  onClick={clearSession}
                  title="Sign out"
                  className="flex h-7 w-7 items-center justify-center rounded-[4px] text-ink-muted hover:bg-surface-muted hover:text-status-danger"
                >
                  <LogOut className="h-3.5 w-3.5" strokeWidth={1.7} />
                </button>
              )}
            </div>
          </div>
        </header>

        {/* Scrollable Workspace Content */}
        <main className="erp-scroll min-w-0 flex-1 overflow-y-auto overflow-x-hidden p-4 lg:p-6">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
