import { Link, useNavigate } from 'react-router'
import { useI18n } from '../i18n/I18nProvider'

/** 403 / 404 / 500 page in the style of the site's error.html. */
export function ErrorPage({ status }: { status: 403 | 404 | 500 }) {
  const { t } = useI18n()
  const navigate = useNavigate()
  const key = status === 500 ? 'error.generic' : `error.${status}`
  return (
    <main className="container error-page">
      <div className="error-illustration" aria-hidden="true">
        ⚠️
      </div>
      <div className="error-code">{status}</div>
      <h1>{t(`${key}.title`)}</h1>
      <p className="muted">{t(`${key}.text`)}</p>
      <div className="row error-actions">
        <Link className="btn btn-primary" to="/dashboard">
          {t('common.backToDashboard')}
        </Link>
        <button type="button" className="btn btn-secondary" onClick={() => navigate(-1)}>
          {t('error.goBack')}
        </button>
      </div>
    </main>
  )
}
