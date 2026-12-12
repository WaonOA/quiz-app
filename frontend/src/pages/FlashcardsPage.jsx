import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { useI18n } from '../i18n/I18nProvider'
import { answerText, textsLabel } from '../utils/answers'
import { ErrorPage } from './ErrorPage'

export function FlashcardsPage() {
  const { id } = useParams()
  const { t } = useI18n()
  const { data, error } = useQuery({ queryKey: ['cards', id], queryFn: () => api(`/quizzes/${id}/cards`) })
  if (error instanceof ApiError) return <ErrorPage status={error.status} code={error.body?.code} />
  if (!data) return null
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
        <Deck cards={data.cards} />
      )}
    </main>
  )
}

/** A card the student did not know goes to the end of the deck, until every card is known. */
function Deck({ cards }) {
  const { t } = useI18n()
  const [deck, setDeck] = useState(cards)
  const [open, setOpen] = useState(false)
  const card = deck[0]
  const known = cards.length - deck.length

  function answer(knew) {
    setDeck(knew ? deck.slice(1) : [...deck.slice(1), card])
    setOpen(false)
  }

  return (
    <section className="cards">
      <p className="muted" role="status">
        {t('cards.known', known, cards.length)}
      </p>
      <progress max={cards.length} value={known} aria-label={t('cards.known', known, cards.length)} />
      {card ? (
        <>
          <button type="button" className="flashcard" aria-expanded={open} onClick={() => setOpen(!open)}>
            {card.imageUrl && <img className="question-image" src={card.imageUrl} alt={t('quiz.take.imageAlt')} />}
            <span className="flashcard-text">{card.text}</span>
            {open ? (
              <span className="flashcard-answer">
                {card.texts.length
                  ? textsLabel(card.type, card.texts)
                  : card.answers.map((o) => answerText(t, card.type, o)).join(', ')}
                {card.explanation && <span className="muted small">{card.explanation}</span>}
              </span>
            ) : (
              <span className="muted small">{t('cards.flip')}</span>
            )}
          </button>
          {open && (
            <div className="live-actions">
              <button type="button" className="btn btn-secondary" onClick={() => answer(false)}>
                {t('cards.again')}
              </button>
              <button type="button" className="btn btn-primary" onClick={() => answer(true)}>
                {t('cards.know')}
              </button>
            </div>
          )}
        </>
      ) : (
        <div className="empty-state">
          <h2>{t('cards.done')}</h2>
          <button type="button" className="btn btn-primary" onClick={() => setDeck(cards)}>
            {t('cards.restart')}
          </button>
        </div>
      )}
    </section>
  )
}
