import { useCallback, useEffect, useRef, useState } from 'react'
import { useI18n } from '../i18n/I18nProvider'

/**
 * Cards in one row that scrolls sideways: by swiping, by the mouse wheel with Shift, or by the arrows,
 * which appear only when there is something to scroll to.
 */
export function QuizRow({ count, children }) {
  const { t } = useI18n()
  const row = useRef(null)
  const [edges, setEdges] = useState({ start: true, end: true })
  const measure = useCallback(() => {
    const el = row.current
    if (!el) return
    setEdges({ start: el.scrollLeft <= 4, end: el.scrollLeft + el.clientWidth >= el.scrollWidth - 4 })
  }, [])
  useEffect(() => {
    measure()
    window.addEventListener('resize', measure)
    return () => window.removeEventListener('resize', measure)
  }, [measure, count])
  // Most of the visible width, so the card cut off at the edge becomes the first one.
  const scroll = (direction) =>
    row.current.scrollBy({ left: direction * row.current.clientWidth * 0.9, behavior: 'smooth' })

  return (
    <div className="quiz-row-wrap">
      {!edges.start && (
        <button
          type="button"
          className="row-arrow prev"
          aria-label={t('dashboard.row.prev')}
          onClick={() => scroll(-1)}
        >
          ‹
        </button>
      )}
      <div className="quiz-row" ref={row} onScroll={measure}>
        {children}
      </div>
      {!edges.end && (
        <button type="button" className="row-arrow next" aria-label={t('dashboard.row.next')} onClick={() => scroll(1)}>
          ›
        </button>
      )}
    </div>
  )
}
