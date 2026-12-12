import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { Deck } from '../components/Deck'
import { GeneralErrors } from '../components/FieldError'
import { toFormErrors } from '../components/formErrors'
import { useI18n } from '../i18n/I18nProvider'
import { ErrorPage } from './ErrorPage'
import { usePageTitle } from '../hooks/usePageTitle'
import { PageStatus } from '../components/QueryStatus'

export function CardSetPage() {
  const { id } = useParams()
  const { t, tp } = useI18n()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const query = useQuery({ queryKey: ['card-sets', id], queryFn: () => api(`/card-sets/${id}`) })
  const { data, error } = query
  usePageTitle(data?.title)
  const remove = useMutation({
    mutationFn: () => api(`/card-sets/${id}`, { method: 'DELETE' }),
    onSuccess: async () => {
      navigate('/sets')
      await Promise.all(
        ['list', 'catalog'].map((part) => queryClient.invalidateQueries({ queryKey: ['card-sets', part] })),
      )
    },
  })
  if (error instanceof ApiError) return <ErrorPage status={error.status} code={error.body?.code} />
  if (!data) return <PageStatus query={query} />

  return (
    <main className="container container-narrow">
      <div className="page-header">
        <div>
          <Link className="small" to="/sets">
            ← {t('sets.title')}
          </Link>
          <h1>{data.title}</h1>
          <p className="muted">
            {tp('plural.cards', data.cardCount)}
            {!data.mine && ` · ${t('sets.by', data.ownerName)}`}
          </p>
          {data.description && <p>{data.description}</p>}
        </div>
      </div>
      {remove.isError && <GeneralErrors errors={toFormErrors(remove.error)} />}
      <div className="set-actions">
        <Link className="btn btn-primary" to={`/sets/${id}/learn`}>
          {t('learn.title')}
        </Link>
        {data.mine && (
          <>
            <Link className="btn btn-secondary" to={`/sets/${id}/edit`}>
              {t('common.edit')}
            </Link>
            <button
              type="button"
              className="btn btn-danger-link"
              disabled={remove.isPending}
              onClick={() => {
                if (window.confirm(t('sets.delete.confirm', data.title))) remove.mutate()
              }}
            >
              {t('common.delete')}
            </button>
          </>
        )}
      </div>
      {data.mine && data.shared && (
        <div className="form-group">
          <label htmlFor="setLink">{t('sets.link')}</label>
          <input
            id="setLink"
            className="input"
            readOnly
            value={`${window.location.origin}/sets/${id}`}
            onFocus={(e) => e.target.select()}
          />
        </div>
      )}
      <Deck
        key={data.cards.map((c) => c.id).join()}
        cards={data.cards.map((c) => ({
          key: c.id,
          front: <span className="flashcard-text">{c.term}</span>,
          back: c.definition,
        }))}
      />
      <section className="section">
        <h2>{t('sets.cards')}</h2>
        <ul className="term-list">
          {data.cards.map((c) => (
            <li key={c.id}>
              <strong>{c.term}</strong>
              <span>{c.definition}</span>
              {c.learned && <span className="tag tag-success">{t('review.learned')}</span>}
            </li>
          ))}
        </ul>
      </section>
    </main>
  )
}
