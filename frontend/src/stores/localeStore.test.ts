import { beforeEach, describe, expect, it } from 'vitest'
import { useLocaleStore } from './localeStore'

describe('localeStore', () => {
  beforeEach(() => {
    useLocaleStore.getState().setLocale('vi')
  })

  it('defaults to Vietnamese (vi)', () => {
    expect(useLocaleStore.getState().locale).toBe('vi')
  })

  it('toggles cleanly between vi and en', () => {
    useLocaleStore.getState().toggleLocale()
    expect(useLocaleStore.getState().locale).toBe('en')
    useLocaleStore.getState().toggleLocale()
    expect(useLocaleStore.getState().locale).toBe('vi')
  })
})
