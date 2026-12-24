import { useLocation } from 'react-router-dom'

interface PlaceholderPageProps {
  title: string
  description: string
  issueRef?: string
}

export function PlaceholderPage({
  title,
  description,
  issueRef,
}: PlaceholderPageProps) {
  const { pathname } = useLocation()

  return (
    <div className="min-w-0 space-y-4">
      <div className="flex flex-wrap items-baseline justify-between gap-2 border-b border-border pb-3">
        <div className="min-w-0">
          <h1 className="text-[20px] font-semibold tracking-tight text-ink">
            {title}
          </h1>
          <p className="mt-0.5 text-[13px] text-ink-secondary">{description}</p>
        </div>
        {issueRef && (
          <span className="shrink-0 rounded-[2px] border border-border bg-surface px-2 py-0.5 font-mono text-[11px] font-medium text-ink-secondary">
            {issueRef}
          </span>
        )}
      </div>

      <div className="rounded-[4px] border border-border bg-surface p-5">
        <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
          <div>
            <div className="text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
              Route
            </div>
            <div className="mt-1 font-mono text-[12px] text-ink">{pathname}</div>
          </div>
          <div>
            <div className="text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
              Company Context
            </div>
            <div className="mt-1 text-[13px] text-ink">
              Gnurt Distribution Co., Ltd.
            </div>
          </div>
          <div>
            <div className="text-[11px] font-semibold uppercase tracking-wide text-ink-muted">
              Status
            </div>
            <div className="mt-1 flex items-center gap-1.5 text-[13px] text-ink">
              <span className="h-1.5 w-1.5 rounded-full bg-status-draft" />
              <span>Awaiting module implementation</span>
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}
