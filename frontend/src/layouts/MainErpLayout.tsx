import { useMemo, useState } from 'react'
import { Link, Outlet, useLocation } from 'react-router-dom'
import {
  ChevronRight,
  LogOut,
  PanelLeftClose,
  PanelLeftOpen,
  Search,
  User as UserIcon,
} from 'lucide-react'
import { NAV_GROUPS } from '@/config/navigation'
import { useAuthStore } from '@/stores/authStore'
import { cn } from '@/lib/utils'

function buildBreadcrumb(pathname: string): string[] {
  const segments = pathname.split('/').filter(Boolean)
  if (segments.length === 0) return ['Dashboard']
  return segments.map((seg) =>
    seg
      .replace(/-/g, ' ')
      .replace(/\b\w/g, (ch) => ch.toUpperCase()),
  )
}

export function MainErpLayout() {
  const [collapsed, setCollapsed] = useState(false)
  const location = useLocation()
  const { user, clearSession, hasPermission } = useAuthStore()

  // Show full navigation structure during Phase 0 shell preview when no user is signed in yet;
  // once authenticated (#4), strictly hide items outside RBAC permissions.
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
      {/* Sidebar */}
      <aside
        className={cn(
          'flex h-full shrink-0 flex-col border-r border-border bg-surface transition-[width] duration-150',
          collapsed ? 'w-[56px]' : 'w-[240px]',
        )}
      >
        {/* Brand Header (48px aligned with top bar) */}
        <div className="flex h-[48px] shrink-0 items-center gap-2 border-b border-border px-3">
          <div className="flex h-6 w-6 shrink-0 items-center justify-center rounded-[3px] bg-brand font-mono text-[11px] font-semibold text-white">
            GE
          </div>
          {!collapsed && (
            <div className="min-w-0">
              <div className="truncate text-[13px] font-semibold tracking-tight text-ink">
                gnurt-erp
              </div>
              <div className="truncate text-[11px] text-ink-muted">
                Gnurt Distribution
              </div>
            </div>
          )}
        </div>

        {/* Navigation Groups */}
        <nav className="erp-scroll flex-1 overflow-y-auto px-2 py-2">
          {visibleGroups.map((group) => (
            <div key={group.title} className="mb-3 last:mb-0">
              {!collapsed && (
                <div className="mb-1 px-2 text-[10px] font-semibold uppercase tracking-wider text-ink-muted">
                  {group.title}
                </div>
              )}
              <div className="space-y-0.5">
                {group.items.map((item) => {
                  const Icon = item.icon
                  const isActive =
                    location.pathname === item.path ||
                    (item.path !== '/dashboard' &&
                      location.pathname.startsWith(`${item.path}/`))

                  return (
                    <Link
                      key={item.path}
                      to={item.path}
                      title={collapsed ? item.label : undefined}
                      className={cn(
                        'flex h-[32px] items-center gap-2.5 rounded-[3px] px-2 text-[13px] transition-colors',
                        collapsed && 'justify-center px-0',
                        isActive
                          ? 'bg-brand-subtle font-medium text-brand'
                          : 'text-ink-secondary hover:bg-surface-muted hover:text-ink',
                      )}
                    >
                      <Icon className="h-[15px] w-[15px] shrink-0" strokeWidth={1.6} />
                      {!collapsed && (
                        <span className="truncate">{item.label}</span>
                      )}
                    </Link>
                  )
                })}
              </div>
            </div>
          ))}
        </nav>

        {/* Sidebar Footer */}
        <div className="border-t border-border p-2">
          <button
            type="button"
            onClick={() => setCollapsed((prev) => !prev)}
            className={cn(
              'flex h-[30px] w-full items-center gap-2 rounded-[3px] px-2 text-[12px] text-ink-secondary hover:bg-surface-muted hover:text-ink',
              collapsed && 'justify-center px-0',
            )}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          >
            {collapsed ? (
              <PanelLeftOpen className="h-[15px] w-[15px]" strokeWidth={1.6} />
            ) : (
              <>
                <PanelLeftClose className="h-[15px] w-[15px]" strokeWidth={1.6} />
                <span>Collapse</span>
              </>
            )}
          </button>
        </div>
      </aside>

      {/* Main Column */}
      <div className="flex min-w-0 flex-1 flex-col overflow-hidden">
        {/* Top Header Bar (48px) */}
        <header className="flex h-[48px] shrink-0 items-center justify-between gap-4 border-b border-border bg-surface px-4">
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
                      ? 'font-medium text-ink'
                      : 'text-ink-muted',
                  )}
                >
                  {crumb}
                </span>
              </span>
            ))}
          </div>

          {/* Right Controls */}
          <div className="flex shrink-0 items-center gap-2">
            {/* Quick Search Trigger */}
            <button
              type="button"
              className="hidden h-[30px] items-center gap-2 rounded-[3px] border border-border bg-canvas px-2.5 text-[12px] text-ink-muted hover:border-border-strong hover:text-ink sm:flex"
            >
              <Search className="h-3.5 w-3.5" strokeWidth={1.6} />
              <span>Quick search</span>
              <kbd className="rounded-[2px] border border-border bg-surface px-1 font-mono text-[10px] text-ink-muted">
                Ctrl K
              </kbd>
            </button>

            {/* Active Branch Indicator */}
            <div className="hidden h-[30px] items-center rounded-[3px] border border-border bg-surface px-2.5 text-[12px] text-ink-secondary md:flex">
              <span className="mr-1.5 h-1.5 w-1.5 rounded-full bg-status-success" />
              <span className="font-mono text-[11px] font-medium">
                {user?.branchCode ?? 'BR-HCM'}
              </span>
            </div>

            {/* User Menu */}
            <div className="flex items-center gap-2 border-l border-border pl-2">
              <div className="flex h-7 w-7 items-center justify-center rounded-[3px] border border-border bg-surface-muted text-ink-secondary">
                <UserIcon className="h-3.5 w-3.5" strokeWidth={1.7} />
              </div>
              <div className="hidden max-w-[140px] leading-tight lg:block">
                <div className="truncate text-[12px] font-medium text-ink">
                  {user?.fullName ?? 'Preview Session'}
                </div>
                <div className="truncate text-[10px] text-ink-muted">
                  {user?.roles[0] ?? 'PHASE 0 SHELL'}
                </div>
              </div>
              {user && (
                <button
                  type="button"
                  onClick={clearSession}
                  title="Sign out"
                  className="flex h-7 w-7 items-center justify-center rounded-[3px] text-ink-muted hover:bg-surface-muted hover:text-status-danger"
                >
                  <LogOut className="h-3.5 w-3.5" strokeWidth={1.6} />
                </button>
              )}
            </div>
          </div>
        </header>

        {/* Scrollable Workspace Content */}
        <main className="erp-scroll min-w-0 flex-1 overflow-y-auto overflow-x-hidden p-4 lg:p-5">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
