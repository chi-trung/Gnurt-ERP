import { describe, expect, it } from 'vitest'
import { formatMoney } from './CurrencyText'

describe('formatMoney', () => {
  it('formats VND with zero fractional digits', () => {
    const out = formatMoney(184500000, 'VND')
    expect(out).toContain('184.500.000')
    expect(out).toContain('₫')
    expect(out).not.toMatch(/,\d+/)
  })

  it('formats USD with two fractional digits', () => {
    expect(formatMoney(1250.5, 'USD')).toBe('$1,250.50')
    expect(formatMoney('49.9', 'USD')).toBe('$49.90')
  })

  it('returns em dash for null, undefined, empty, or invalid inputs', () => {
    expect(formatMoney(null)).toBe('—')
    expect(formatMoney(undefined)).toBe('—')
    expect(formatMoney('')).toBe('—')
    expect(formatMoney('not-a-number')).toBe('—')
  })
})
