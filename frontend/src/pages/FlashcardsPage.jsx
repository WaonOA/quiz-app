import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { Deck } from '../components/Deck'
import { useI18n } from '../i18n/I18nProvider'
import { answerText, textsLabel } from '../utils/answers'
import { ErrorPage } from './ErrorPage'
import { usePageTitle } from '../hooks/usePageTitle'
import { PageStatus } from '../components/QueryStatus'

export function FlashcardsPage() {
  const { id } = useParams()
  const { t } = useI18n()
  const query = useQuery({ queryKey: ['cards', id], queryFn: () => api(`/quizzes/${id}/cards`) })
  const { data, error } = query
  usePageTitle(data?.quizTitle)
  if (error instanceof ApiError) return <ErrorPage status={error.status} code={error.body?.code} />
  if (!data) return <PageStatus query={query} />
  return (
    <main className="container container-narrow">
      <div className="page-header">
        <div>
          <Link className="small" to="/dashboard">
            ← {t('common.backToDashboard')}
          </Link>
          <h1>{data.quizTitle}</h1>
          <p className="muted">{t('cards.hint')}</p>
        </div>
      </div>
      {data.cards.length === 0 ? (
        <div className="empty-state">
          <p>{t('cards.empty')}</p>
        </div>
      ) : (
        <Deck
          cards={data.cards.map((card) => ({
            key: card.questionId,
            front: (
              <>
                {card.imageUrl && <img className="question-image" src={card.imageUrl} alt={t('quiz.take.imageAlt')} />}
                <span className="flashcard-text">{card.text}</span>
              </>
            ),
            back: (
              <>
                {card.texts.length
                  ? textsLabel(card.type, card.texts)
                  : card.answers.map((o) => answerText(t, card.type, o)).join(', ')}
                {card.explanation && <span className="muted small">{card.explanation}</span>}
              </>
            ),
          }))}
        />
      )}
    </main>
  )
}
