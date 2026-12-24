import { forwardRef, type ButtonHTMLAttributes } from 'react'
import { cva, type VariantProps } from 'class-variance-authority'
import { Loader2 } from 'lucide-react'
import { cn } from '@/lib/utils'

const buttonVariants = cva(
  'inline-flex shrink-0 items-center justify-center gap-1.5 whitespace-nowrap rounded-[3px] text-[12px] font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand/30 disabled:pointer-events-none disabled:opacity-50',
  {
    variants: {
      variant: {
        primary: 'bg-brand text-white hover:bg-brand-hover border border-brand',
        secondary:
          'bg-surface text-ink border border-border-strong hover:bg-surface-muted',
        ghost:
          'bg-transparent text-ink-secondary border border-transparent hover:bg-surface-muted hover:text-ink',
        danger:
          'bg-status-danger text-white border border-status-danger hover:bg-[#991b1b]',
        dangerOutline:
          'bg-surface text-status-danger border border-status-danger/40 hover:border-status-danger hover:bg-[#fef2f2]',
      },
      size: {
        xs: 'h-[26px] px-2 text-[11px]',
        sm: 'h-[30px] px-2.5 text-[12px]',
        md: 'h-[34px] px-3.5 text-[13px]',
      },
    },
    defaultVariants: {
      variant: 'secondary',
      size: 'sm',
    },
  },
)

export interface ButtonProps
  extends ButtonHTMLAttributes<HTMLButtonElement>,
    VariantProps<typeof buttonVariants> {
  loading?: boolean
}

export const Button = forwardRef<HTMLButtonElement, ButtonProps>(
  ({ className, variant, size, loading, disabled, children, type = 'button', ...props }, ref) => {
    return (
      <button
        ref={ref}
        type={type}
        disabled={disabled || loading}
        className={cn(buttonVariants({ variant, size }), className)}
        {...props}
      >
        {loading && <Loader2 className="h-3.5 w-3.5 animate-spin" strokeWidth={1.8} />}
        {children}
      </button>
    )
  },
)
Button.displayName = 'Button'
