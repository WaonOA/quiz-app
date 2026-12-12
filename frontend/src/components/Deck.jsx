import { useState } from 'react'
import { useI18n } from '../i18n/I18nProvider'

/**
 * Cards to flip: `[{ key, front, back }]`. A card the user did not know goes to the end of the deck, until every card
 * is known.
 */
export function Deck({ cards }) {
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
            {card.front}
            {open ? (
              <span className="flashcard-answer">{card.back}</span>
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
