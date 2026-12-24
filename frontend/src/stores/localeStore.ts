import { create } from 'zustand'

export type Locale = 'vi' | 'en'

interface LocaleState {
  locale: Locale
  setLocale: (locale: Locale) => void
  toggleLocale: () => void
}

function readInitialLocale(): Locale {
  if (typeof window === 'undefined') return 'vi'
  const saved = window.localStorage.getItem('gnurt-erp-locale')
  return saved === 'en' ? 'en' : 'vi'
}

export const useLocaleStore = create<LocaleState>((set) => ({
  locale: readInitialLocale(),

  setLocale: (locale) => {
    if (typeof window !== 'undefined') {
      window.localStorage.setItem('gnurt-erp-locale', locale)
      document.documentElement.lang = locale
    }
    set({ locale })
  },

  toggleLocale: () =>
    set((state) => {
      const next: Locale = state.locale === 'vi' ? 'en' : 'vi'
      if (typeof window !== 'undefined') {
        window.localStorage.setItem('gnurt-erp-locale', next)
        document.documentElement.lang = next
      }
      return { locale: next }
    }),
}))
