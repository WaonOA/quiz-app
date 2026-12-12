import { useEffect, useState } from 'react'
import { useI18n } from '../i18n/I18nProvider'

/** The installed app also opens without a connection; this says why nothing loads. */
export function OfflineBanner() {
  const { t } = useI18n()
  const [offline, setOffline] = useState(() => !navigator.onLine)
  const [startedOffline] = useState(offline)
  useEffect(() => {
    const lost = () => setOffline(true)
    const back = () => {
      setOffline(false)
      // Opened without a connection, the app could not restore the session: start again.
      if (startedOffline) window.location.reload()
    }
    window.addEventListener('offline', lost)
    window.addEventListener('online', back)
    return () => {
      window.removeEventListener('offline', lost)
      window.removeEventListener('online', back)
    }
  }, [startedOffline])
  return offline ? (
    <div className="offline-banner" role="alert">
      {t('common.offline')}
    </div>
  ) : null
}
