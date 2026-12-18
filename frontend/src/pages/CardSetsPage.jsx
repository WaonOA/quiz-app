import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { api } from '../api/client'
import { Pager } from '../components/Pager'
import { QueryStatus } from '../components/QueryStatus'
import { useDebounced } from '../hooks/useDebounced'
import { usePageTitle } from '../hooks/usePageTitle'
import { useI18n } from '../i18n/I18nProvider'

/** The user's own card sets with the public ones they have started to learn, then the catalog of public sets. */
export function CardSetsPage() {
  const { t } = useI18n()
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
      <section className="section">
        <div className="section-title">
          <h2>{t('sets.mine')}</h2>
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
            <SetCard key={s.id} set={s} progress />
          ))}
        </div>
      </section>
      <Catalog />
    </main>
  )
}

export function SetCard({ set: s, progress }) {
  const { t, tp } = useI18n()
  const about = s.mine ? t(s.shared ? 'sets.public' : 'sets.private') : t('sets.by', s.ownerName)
  return (
    <Link className="card class-card set-card" to={`/sets/${s.id}`}>
      <h3>{s.title}</h3>
      {s.description && <p className="muted">{s.description}</p>}
      <p className="muted small">
        {tp('plural.cards', s.cardCount)} · {progress ? about : t('sets.by', s.ownerName)}
      </p>
      {progress && (
        <>
          <progress max={s.cardCount} value={s.learnedCount} aria-hidden="true" />
          <p className="muted small">{t('cards.known', s.learnedCount, s.cardCount)}</p>
        </>
      )}
    </Link>
  )
}

const PAGE_SIZE = 12

function Catalog() {
  const { t } = useI18n()
  const [search, setSearch] = useState('')
  const q = useDebounced(search.trim(), 300)
  // A page belongs to one search; another search starts again at the first page.
  const [paging, setPaging] = useState({ q, page: 0 })
  const page = paging.q === q ? paging.page : 0
  const query = useQuery({
    queryKey: ['card-sets', 'catalog', q, page],
    queryFn: () => {
      const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) })
      if (q) params.set('q', q)
      return api(`/card-sets/catalog?${params}`)
    },
    placeholderData: keepPreviousData,
  })
  const { data } = query
  return (
    <section className="section">
      <div className="section-title">
        <h2>{t('sets.catalog')}</h2>
        <div className="catalog-filters">
          <input
            className="input"
            type="search"
            value={search}
            placeholder={t('sets.catalog.search')}
            aria-label={t('sets.catalog.search')}
            onChange={(e) => setSearch(e.target.value)}
          />
        </div>
      </div>
      <QueryStatus query={query} />
      {data?.items.length === 0 && (
        <div className="empty-state">
          <h3>{t('sets.catalog.empty.title')}</h3>
          <p>{t('sets.catalog.empty.text')}</p>
        </div>
      )}
      <div className="quiz-grid">
        {data?.items.map((s) => (
          <SetCard key={s.id} set={s} />
        ))}
      </div>
      {data?.items.length > 0 && (
        <p className="muted small catalog-count">{t('sets.catalog.count', data.totalItems)}</p>
      )}
      <Pager page={page} totalPages={data?.totalPages ?? 0} onChange={(next) => setPaging({ q, page: next })} />
    </section>
  )
}
