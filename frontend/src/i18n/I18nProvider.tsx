import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { createT, isLang, type Lang, type T, type TP } from './i18n'

const STORAGE_KEY = 'quiz.lang'

interface I18nValue {
  lang: Lang
  setLang: (lang: Lang) => void
  t: T
  tp: TP
  /** Whether a translation exists (for optional keys like category names). */
  has: (key: string) => boolean
}

const I18nContext = createContext<I18nValue | null>(null)

function initialLang(): Lang {
  const saved = localStorage.getItem(STORAGE_KEY)
  if (isLang(saved)) return saved
  const browser = navigator.language?.slice(0, 2).toLowerCase()
  if (isLang(browser)) return browser
  return 'ru'
}

export function I18nProvider({ children }: { children: ReactNode }) {
  const [lang, setLangState] = useState<Lang>(initialLang)

  useEffect(() => {
    document.documentElement.lang = lang
  }, [lang])

  const setLang = useCallback((next: Lang) => {
    localStorage.setItem(STORAGE_KEY, next)
    document.documentElement.lang = next
    setLangState(next)
  }, [])

  const value = useMemo(() => ({ lang, setLang, ...createT(lang) }), [lang, setLang])
  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>
}

export function useI18n(): I18nValue {
  const value = useContext(I18nContext)
  if (!value) throw new Error('useI18n must be used inside <I18nProvider>')
  return value
}
