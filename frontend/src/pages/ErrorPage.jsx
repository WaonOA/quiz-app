import { Link, useNavigate } from 'react-router'
import { useI18n } from '../i18n/I18nProvider'

/**
 * 403 / 404 / 500 page in the style of the site's error.html. With `code` (a translated API error code,
 * e.g. live.error.ended) it explains that specific problem instead of the generic text.
 */
export function ErrorPage({ status, code }) {
  const { t, has } = useI18n()
  const navigate = useNavigate()
  const known = status === 403 || status === 404
  const key = known ? `error.${status}` : 'error.generic'
  const explained = code && has(code)
  return (
    <main className="container error-page">
      <div className="error-illustration" aria-hidden="true">
        ⚠️
      </div>
      {!explained && <div className="error-code">{status}</div>}
      <h1>{t(`${key}.title`)}</h1>
      <p className="muted">{explained ? t(code) : t(`${key}.text`)}</p>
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
