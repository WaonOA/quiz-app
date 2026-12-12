import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api } from '../api/client'
import { useI18n } from '../i18n/I18nProvider'
import { usePageTitle } from '../hooks/usePageTitle'
import { QueryStatus } from '../components/QueryStatus'

/** The user's own card sets and the shared ones they have started to learn. */
export function CardSetsPage() {
  const { t, tp } = useI18n()
  const query = useQuery({ queryKey: ['card-sets', 'list'], queryFn: () => api('/card-sets') })
  const { data } = query
  usePageTitle(t('sets.title'))
  return (
    <main className="container">
      <div className="page-header">
        <div>
          <h1>{t('sets.title')}</h1>
          <p className="muted">{t('sets.subtitle')}</p>
        </div>
        <Link className="btn btn-primary" to="/sets/new">
          {t('sets.create')}
        </Link>
      </div>
      <QueryStatus query={query} />
      {data?.length === 0 && (
        <div className="empty-state">
          <h3>{t('sets.empty.title')}</h3>
          <p>{t('sets.empty.text')}</p>
        </div>
      )}
      <div className="quiz-grid">
        {data?.map((s) => (
          <Link key={s.id} className="card class-card set-card" to={`/sets/${s.id}`}>
            <h3>{s.title}</h3>
            {s.description && <p className="muted">{s.description}</p>}
            <p className="muted small">
              {tp('plural.cards', s.cardCount)}
              {!s.mine && ` · ${t('sets.by', s.ownerName)}`}
            </p>
            <progress max={s.cardCount} value={s.learnedCount} aria-hidden="true" />
            <p className="muted small">{t('cards.known', s.learnedCount, s.cardCount)}</p>
          </Link>
        ))}
      </div>
    </main>
  )
}
