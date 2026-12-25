import { AlertCircle, CheckCircle2, Info, X } from 'lucide-react'
import { useToastStore } from '@/stores/toastStore'
import { cn } from '@/lib/utils'

export function ToastHost() {
  const items = useToastStore((s) => s.items)
  const dismiss = useToastStore((s) => s.dismiss)

  if (items.length === 0) return null

  return (
    <div
      className="pointer-events-none fixed bottom-4 right-4 z-[80] flex w-full max-w-[360px] flex-col gap-2"
      role="status"
      aria-live="polite"
    >
      {items.map((item) => {
        const Icon =
          item.tone === 'success'
            ? CheckCircle2
            : item.tone === 'error'
              ? AlertCircle
              : Info
        return (
          <div
            key={item.id}
            className={cn(
              'pointer-events-auto flex items-start gap-2.5 rounded-[5px] border bg-surface px-3.5 py-2.5 shadow-[0_8px_24px_rgba(15,23,42,0.12)]',
              item.tone === 'success' && 'border-[#bbf7d0]',
              item.tone === 'error' && 'border-[#fecaca]',
              item.tone === 'info' && 'border-[#bfdbfe]',
            )}
          >
            <Icon
              className={cn(
                'mt-0.5 h-4 w-4 shrink-0',
                item.tone === 'success' && 'text-[#15803d]',
                item.tone === 'error' && 'text-[#b91c1c]',
                item.tone === 'info' && 'text-[#1d4e89]',
              )}
              strokeWidth={1.9}
            />
            <div className="min-w-0 flex-1">
              <div className="text-[12.5px] font-medium text-ink">{item.title}</div>
              {item.message && (
                <div className="mt-0.5 text-[11.5px] text-ink-secondary">
                  {item.message}
                </div>
              )}
            </div>
            <button
              type="button"
              onClick={() => dismiss(item.id)}
              aria-label="Close"
              className="rounded-[2px] p-0.5 text-ink-muted hover:bg-surface-muted hover:text-ink"
            >
              <X className="h-3.5 w-3.5" strokeWidth={1.7} />
            </button>
          </div>
        )
      })}
    </div>
  )
}
