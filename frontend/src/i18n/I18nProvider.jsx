import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { createT, isLang } from './i18n'

const STORAGE_KEY = 'quiz.lang'

const I18nContext = createContext(null)

function initialLang() {
  const saved = localStorage.getItem(STORAGE_KEY)
  if (isLang(saved)) return saved
  const browser = navigator.language?.slice(0, 2).toLowerCase()
  if (isLang(browser)) return browser
  return 'ru'
}

export function I18nProvider({ children }) {
  const [lang, setLangState] = useState(initialLang)

  useEffect(() => {
    document.documentElement.lang = lang
  }, [lang])

  const setLang = useCallback((next) => {
    localStorage.setItem(STORAGE_KEY, next)
    document.documentElement.lang = next
    setLangState(next)
  }, [])

  const value = useMemo(() => ({ lang, setLang, ...createT(lang) }), [lang, setLang])
  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>
}

export function useI18n() {
  const value = useContext(I18nContext)
  if (!value) throw new Error('useI18n must be used inside <I18nProvider>')
  return value
}
