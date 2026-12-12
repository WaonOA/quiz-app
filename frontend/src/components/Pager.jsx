import { useI18n } from '../i18n/I18nProvider'

/** Previous / Next under a catalog; nothing when everything fits on one page. `page` counts from 0. */
export function Pager({ page, totalPages, onChange }) {
  const { t } = useI18n()
  if (totalPages <= 1) return null
  return (
    <nav className="pager" aria-label={t('dashboard.catalog.pages')}>
      <button
        type="button"
        className="btn btn-secondary btn-sm"
        disabled={page === 0}
        onClick={() => onChange(page - 1)}
      >
        {t('common.previous')}
      </button>
      <span className="muted small">{t('dashboard.catalog.page', page + 1, totalPages)}</span>
      <button
        type="button"
        className="btn btn-secondary btn-sm"
        disabled={page + 1 >= totalPages}
        onClick={() => onChange(page + 1)}
      >
        {t('common.next')}
      </button>
    </nav>
  )
}
