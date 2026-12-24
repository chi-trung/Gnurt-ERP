import { Check } from 'lucide-react'
import { cn } from '@/lib/utils'

interface DocumentStepperProps {
  steps: string[]
  /** 0-indexed current step */
  currentStep: number
  isErrorState?: boolean
  className?: string
}

/**
 * Compact flat linear workflow bar for ERP documents (PR/PO/SO/DO/Bill/Invoice).
 * Ref: docs/05-frontend-spec.md#62
 */
export function DocumentStepper({
  steps,
  currentStep,
  isErrorState = false,
  className,
}: DocumentStepperProps) {
  return (
    <div className={cn('flex flex-wrap items-center gap-1.5', className)}>
      {steps.map((label, idx) => {
        const done = !isErrorState && idx < currentStep
        const active = idx === currentStep
        return (
          <div key={label} className="flex items-center gap-1.5">
            {idx > 0 && (
              <span
                className={cn(
                  'h-[1px] w-4',
                  done ? 'bg-brand' : 'bg-border-strong',
                )}
              />
            )}
            <span
              className={cn(
                'inline-flex items-center gap-1 whitespace-nowrap rounded-[2px] border px-1.5 py-0.5 text-[11px] font-medium',
                done && 'border-brand/40 bg-brand-subtle text-brand',
                active && !isErrorState && 'border-brand bg-brand text-white',
                active && isErrorState && 'border-status-danger bg-status-danger text-white',
                !done && !active && 'border-border bg-canvas text-ink-muted',
              )}
            >
              {done && <Check className="h-2.5 w-2.5" strokeWidth={2.2} />}
              {label}
            </span>
          </div>
        )
      })}
    </div>
  )
}
