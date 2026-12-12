import { useI18n } from '../i18n/I18nProvider'

/** Shown when a page breaks, or its files are gone because a new version of the site is out. */
export function CrashPage() {
  const { t } = useI18n()
  return (
    <main className="container error-page">
      <div className="error-illustration" aria-hidden="true">
        ⚠️
      </div>
      <h1>{t('error.generic.title')}</h1>
      <p className="muted">{t('error.crash')}</p>
      <div className="row error-actions">
        <button type="button" className="btn btn-primary" onClick={() => window.location.reload()}>
          {t('common.reload')}
        </button>
        <a className="btn btn-secondary" href="/dashboard">
          {t('common.backToDashboard')}
        </a>
      </div>
    </main>
  )
}
