import { useEffect, useRef } from 'react'
import { useBlocker } from 'react-router'
import { useI18n } from '../i18n/I18nProvider'

/** Asks before leaving a form with unsaved changes. Call the returned function once they are saved. */
export function useUnsavedChanges(dirty) {
  const { t } = useI18n()
  const unsaved = useRef(false)
  useEffect(() => {
    unsaved.current = dirty
    if (!dirty) return undefined
    // Closing or reloading the tab; the browser shows its own text.
    const warn = (e) => {
      if (unsaved.current) e.preventDefault()
    }
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [dirty])
  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      unsaved.current &&
      currentLocation.pathname !== nextLocation.pathname &&
      nextLocation.pathname !== '/login' && // the session is over, staying is impossible
      !window.confirm(t('common.unsaved')),
  )
  useEffect(() => {
    if (blocker.state === 'blocked') blocker.reset()
  }, [blocker])
  return () => {
    unsaved.current = false
  }
}
