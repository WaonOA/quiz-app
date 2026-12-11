import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import type { QuizResult } from '../api/types'
import { useI18n } from '../i18n/I18nProvider'
import { answerLabel } from '../utils/answers'
import { categoryLabel } from '../utils/category'
import { clock } from '../utils/duration'
import { ErrorPage } from './ErrorPage'

export function QuizResultPage() {
  const { id } = useParams()
  const { t, has } = useI18n()
  const query = useQuery({ queryKey: ['attempt', id], queryFn: () => api<QuizResult>(`/attempts/${id}`) })

  if (query.error instanceof ApiError) {
    if (query.error.status === 403 || query.error.status === 404) return <ErrorPage status={query.error.status} />
    return <ErrorPage status={500} />
  }
  const result = query.data
  if (!result) return null

  return (
    <main className="container container-narrow">
      <section className="panel result-hero">
        <span className="tag">{categoryLabel(t, has, result.categoryCode, result.categoryName)}</span>
        {result.live && <span className="tag tag-live">{t('common.live')}</span>}
        <h1 style={{ marginTop: 10 }}>{result.quizTitle}</h1>
        <div className="muted">{t('result.yourScore')}</div>
        <div className="result-score">{result.scorePercent}%</div>
      </section>

      <div className="stat-grid">
        <div className="stat-block">
          <div className="stat-label">{t('result.correct')}</div>
          <div className="stat-value primary">{result.correctCount}</div>
        </div>
        <div className="stat-block">
          <div className="stat-label">{t('result.incorrect')}</div>
          <div className="stat-value error">{result.incorrectCount}</div>
        </div>
        <div className="stat-block">
          <div className="stat-label">{t('result.timeSpent')}</div>
          <div className="stat-value">{clock(result.timeSpentSeconds)}</div>
        </div>
      </div>

      <h2>{t('result.review')}</h2>
      <div className="review-list">
        {result.items.map((item) => (
          <article key={item.number} className={`card review-item${item.correct ? '' : ' incorrect'}`}>
            {item.imageUrl && (
              <img className="question-image question-image-sm" src={item.imageUrl} alt={t('quiz.take.imageAlt')} />
            )}
            <div className="row">
              <strong>
                {item.number}. {item.questionText}
              </strong>
              <span className="tag tag-muted">{t(`enum.questionType.${item.type}`)}</span>
              <span className="spacer" />
              <span className={item.correct ? 'status-correct' : 'status-incorrect'}>
                {t(item.correct ? 'result.status.correct' : 'result.status.incorrect')}
              </span>
            </div>
            <p className="answer-line">
              <span className="muted">
                {t(item.selectedAnswers.length > 1 ? 'result.yourAnswers' : 'result.yourAnswer')}
              </span>{' '}
              {item.selectedAnswers.length === 0 ? (
                <span className="status-incorrect">{t('result.noAnswer')}</span>
              ) : (
                <span>{item.selectedAnswers.map((o) => answerLabel(t, item.type, o)).join(', ')}</span>
              )}
            </p>
            {!item.correct && (
              <p className="answer-line">
                <span className="muted">
                  {t(item.correctAnswers.length > 1 ? 'result.correctAnswers' : 'result.correctAnswer')}
                </span>{' '}
                <span className="status-correct">
                  {item.correctAnswers.map((o) => answerLabel(t, item.type, o)).join(', ')}
                </span>
              </p>
            )}
          </article>
        ))}
      </div>

      <div className="take-actions">
        <Link className="btn btn-secondary" to="/dashboard">
          {t('common.backToDashboard')}
        </Link>
        <Link className="btn btn-primary" to={`/quizzes/${result.quizId}/take`}>
          {t('result.retry')}
        </Link>
      </div>
    </main>
  )
}
