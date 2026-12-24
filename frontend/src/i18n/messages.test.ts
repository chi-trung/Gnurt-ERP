import { describe, expect, it } from 'vitest'
import { NAV_GROUPS } from '@/config/navigation'
import { translateHeader, translateNav } from './messages'

describe('VI/EN i18n coverage', () => {
  it('translates every sidebar group and item label to Vietnamese', () => {
    for (const group of NAV_GROUPS) {
      expect(translateNav(group.title, 'vi')).not.toBe(group.title)
      for (const item of group.items) {
        expect(translateNav(item.label, 'vi')).not.toBe(item.label)
      }
    }
  })

  it('keeps English labels untouched in en mode', () => {
    expect(translateNav('Purchase Orders', 'en')).toBe('Purchase Orders')
    expect(translateHeader('Moving Avg Cost', 'en')).toBe('Moving Avg Cost')
  })

  it('translates common ERP DataTable headers to Vietnamese', () => {
    expect(translateHeader('Status', 'vi')).toBe('Trạng thái')
    expect(translateHeader('Actions', 'vi')).toBe('Thao tác')
    expect(translateHeader('PO No.', 'vi')).toBe('Số đơn mua')
    expect(translateHeader('Total Debit', 'vi')).toBe('Tổng Nợ')
    expect(translateHeader('Moving Avg Cost', 'vi')).toBe('Giá vốn bình quân')
    expect(translateHeader('Net Payout', 'vi')).toBe('Thực lãnh')
  })
})
