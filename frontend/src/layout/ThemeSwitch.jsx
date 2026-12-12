import { useState } from 'react'
import { useI18n } from '../i18n/I18nProvider'

const root = document.documentElement

/** Light or dark. Until the first click the system setting decides (see index.html). */
export function ThemeSwitch() {
  const { t } = useI18n()
  const [dark, setDark] = useState(root.dataset.theme === 'dark')

  function toggle() {
    const next = dark ? 'light' : 'dark'
    root.dataset.theme = next
    localStorage.setItem('quiz.theme', next)
    setDark(!dark)
  }

  const label = t(dark ? 'theme.toLight' : 'theme.toDark')
  return (
    <button type="button" className="theme-switch" aria-label={label} title={label} onClick={toggle}>
      <span aria-hidden="true">{dark ? '☀️' : '🌙'}</span>
    </button>
  )
}
