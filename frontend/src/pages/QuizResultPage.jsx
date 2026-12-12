import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { AttemptReview, AttemptScore } from '../components/AttemptReview'
import { useI18n } from '../i18n/I18nProvider'
import { categoryLabel } from '../utils/category'
import { ErrorPage } from './ErrorPage'
import { usePageTitle } from '../hooks/usePageTitle'
import { PageStatus } from '../components/QueryStatus'

export function QuizResultPage() {
  const { id } = useParams()
  const { t, has } = useI18n()
  const query = useQuery({ queryKey: ['attempt', id], queryFn: () => api(`/attempts/${id}`) })

  usePageTitle(query.data?.quizTitle)

  if (query.error instanceof ApiError) {
    if (query.error.status === 403 || query.error.status === 404) return <ErrorPage status={query.error.status} />
    return <ErrorPage status={500} />
  }
  const result = query.data
  if (!result) return <PageStatus query={query} />

  return (
    <main className="container">
      <div className="page-header">
        <div>
          <h1>{t('result.title')}</h1>
          <p className="muted">
            {result.quizTitle} · {categoryLabel(t, has, result.categoryCode, result.categoryName)}
            {result.live && <span className="tag tag-live">{t('common.live')}</span>}
          </p>
        </div>
        <span className="status-correct">{t('result.completed')}</span>
      </div>

      <div className="result-layout">
        <aside className="result-aside">
          <AttemptScore result={result} title={t('result.yourScore')} />
          <Link className="btn btn-primary btn-block" to={`/quizzes/${result.quizId}/take`}>
            {t('result.retry')}
          </Link>
          {result.flashcards && (
            <Link className="btn btn-secondary btn-block" to={`/quizzes/${result.quizId}/cards`}>
              {t('cards.title')}
            </Link>
          )}
          <Link className="btn btn-secondary btn-block" to="/dashboard">
            {t('common.backToDashboard')}
          </Link>
          <p className="muted small">{t('result.saved')}</p>
        </aside>

        <AttemptReview items={result.items} answerTitle={t('result.col.answer')} />
      </div>
    </main>
  )
}
