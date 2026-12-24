import { useLocaleStore } from '@/stores/localeStore'

/**
 * Lightweight bilingual helper:
 *   const tr = useTr()
 *   <h1>{tr('Sản phẩm', 'Products')}</h1>
 */
export function useTr(): (vi: string, en: string) => string {
  const locale = useLocaleStore((s) => s.locale)
  return (vi, en) => (locale === 'vi' ? vi : en)
}
