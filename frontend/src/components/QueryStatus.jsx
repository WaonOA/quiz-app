import { useI18n } from '../i18n/I18nProvider'

/** What to show instead of data: that it is loading, or why it is not there with a way to try again. */
export function QueryStatus({ query }) {
  const { t } = useI18n()
  if (query.data !== undefined) return null
  if (query.isError) {
    return (
      <div className="alert alert-error load-failed" role="alert">
        {t('error.load')}
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={query.isFetching}
          onClick={() => query.refetch()}
        >
          {t('common.retry')}
        </button>
      </div>
    )
  }
  return <Loading />
}

export function Loading() {
  const { t } = useI18n()
  return (
    <p className="muted loading">
      <span className="spinner" aria-hidden="true" /> {t('common.loading')}
    </p>
  )
}

/** The same for a page that has nothing else to show yet. */
export function PageStatus({ query }) {
  return <main className="container">{query ? <QueryStatus query={query} /> : <Loading />}</main>
}
