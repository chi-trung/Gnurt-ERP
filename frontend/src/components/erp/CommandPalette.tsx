import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { CornerDownLeft, Search, X } from 'lucide-react'
import { NAV_GROUPS } from '@/config/navigation'
import { translateNav } from '@/i18n/messages'
import { useLocaleStore } from '@/stores/localeStore'

interface CommandPaletteProps {
  open: boolean
  onClose: () => void
}

/**
 * Global Ctrl+K Command Palette popup for instant jumping across all ERP modules.
 */
export function CommandPalette({ open, onClose }: CommandPaletteProps) {
  const navigate = useNavigate()
  const locale = useLocaleStore((s) => s.locale)
  const [query, setQuery] = useState('')

  useEffect(() => {
    if (open) setQuery('')
  }, [open])

  useEffect(() => {
    if (!open) return
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [open, onClose])

  const allItems = useMemo(
    () =>
      NAV_GROUPS.flatMap((group) =>
        group.items.map((item) => ({
          ...item,
          groupTitle: translateNav(group.title, locale),
          displayLabel: translateNav(item.label, locale),
        })),
      ),
    [locale],
  )

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase()
    if (!q) return allItems
    return allItems.filter(
      (item) =>
        item.displayLabel.toLowerCase().includes(q) ||
        item.label.toLowerCase().includes(q) ||
        item.groupTitle.toLowerCase().includes(q) ||
        item.path.toLowerCase().includes(q),
    )
  }, [allItems, query])

  if (!open) return null

  return (
    <div
      className="fixed inset-0 z-50 flex items-start justify-center bg-ink/40 px-4 pt-[12vh] backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      onClick={onClose}
    >
      <div
        className="w-full max-w-[540px] overflow-hidden rounded-[8px] border border-border-strong bg-surface shadow-[0_16px_48px_rgba(15,23,42,0.2)]"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center gap-2.5 border-b border-border px-4 py-3">
          <Search className="h-4 w-4 shrink-0 text-ink-muted" strokeWidth={1.8} />
          <input
            autoFocus
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder={
              locale === 'vi'
                ? 'Tìm nhanh màn hình, chức năng...'
                : 'Jump to any screen or module...'
            }
            className="w-full bg-transparent text-[13.5px] text-ink placeholder:text-ink-muted focus:outline-none"
          />
          <button
            type="button"
            onClick={onClose}
            className="rounded-[3px] p-1 text-ink-muted hover:bg-surface-muted hover:text-ink"
          >
            <X className="h-4 w-4" strokeWidth={1.7} />
          </button>
        </div>

        <div className="erp-scroll max-h-[340px] overflow-y-auto p-2">
          {filtered.length === 0 ? (
            <div className="py-10 text-center text-[13px] text-ink-muted">
              {locale === 'vi' ? 'Không tìm thấy kết quả phù hợp.' : 'No matching screens.'}
            </div>
          ) : (
            <div className="space-y-0.5">
              {filtered.map((item) => {
                const Icon = item.icon
                return (
                  <button
                    key={item.path}
                    type="button"
                    onClick={() => {
                      navigate(item.path)
                      onClose()
                    }}
                    className="group flex w-full items-center justify-between gap-3 rounded-[5px] px-3 py-2 text-left transition-colors hover:bg-brand-subtle"
                  >
                    <div className="flex min-w-0 items-center gap-2.5">
                      <Icon
                        className="h-4 w-4 shrink-0 text-ink-muted group-hover:text-brand"
                        strokeWidth={1.7}
                      />
                      <span className="truncate text-[13px] font-medium text-ink group-hover:text-brand">
                        {item.displayLabel}
                      </span>
                    </div>
                    <div className="flex shrink-0 items-center gap-2">
                      <span className="text-[11px] text-ink-muted">{item.groupTitle}</span>
                      <CornerDownLeft className="h-3.5 w-3.5 text-ink-muted opacity-0 group-hover:opacity-100" />
                    </div>
                  </button>
                )
              })}
            </div>
          )}
        </div>

        <div className="flex items-center justify-between border-t border-border bg-surface-muted px-4 py-2 text-[11px] text-ink-muted">
          <span>
            {locale === 'vi'
              ? 'Bấm ESC để đóng · Ctrl+K mở nhanh ở mọi trang'
              : 'Press ESC to close · Ctrl+K anywhere'}
          </span>
          <span className="tabular-nums">{filtered.length}</span>
        </div>
      </div>
    </div>
  )
}
