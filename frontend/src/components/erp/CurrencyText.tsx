import { cn } from '@/lib/utils'

interface CurrencyTextProps {
  value: number | string | null | undefined
  currency?: 'VND' | 'USD'
  showSymbol?: boolean
  highlightNegative?: boolean
  className?: string
}

const formatterCache = new Map<string, Intl.NumberFormat>()

function getFormatter(currency: string, showSymbol: boolean): Intl.NumberFormat {
  const key = `${currency}:${showSymbol}`
  let fmt = formatterCache.get(key)
  if (!fmt) {
    const isVnd = currency === 'VND'
    fmt = new Intl.NumberFormat(isVnd ? 'vi-VN' : 'en-US', {
      style: showSymbol ? 'currency' : 'decimal',
      currency,
      minimumFractionDigits: isVnd ? 0 : 2,
      maximumFractionDigits: isVnd ? 0 : 2,
    })
    formatterCache.set(key, fmt)
  }
  return fmt
}

export function formatMoney(
  value: number | string | null | undefined,
  currency: 'VND' | 'USD' = 'VND',
  showSymbol = true,
): string {
  if (value === null || value === undefined || value === '') return '—'
  const numeric = typeof value === 'string' ? Number(value) : value
  if (!Number.isFinite(numeric)) return '—'
  return getFormatter(currency, showSymbol).format(numeric)
}

export function CurrencyText({
  value,
  currency = 'VND',
  showSymbol = true,
  highlightNegative = true,
  className,
}: CurrencyTextProps) {
  const numeric = typeof value === 'string' ? Number(value) : value
  const isNegative =
    highlightNegative && typeof numeric === 'number' && Number.isFinite(numeric) && numeric < 0

  return (
    <span
      className={cn(
        'tabular-nums whitespace-nowrap',
        isNegative ? 'text-status-danger' : 'text-ink',
        className,
      )}
    >
      {formatMoney(value, currency, showSymbol)}
    </span>
  )
}
