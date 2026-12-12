import { useI18n } from '../i18n/I18nProvider'
import { moveItem, pickMatch } from '../utils/answers'

/**
 * Input for the question types answered with texts. `texts` is the answer as it is sent to the server:
 * one typed text, the items in the chosen order, or the chosen counterpart of every left item.
 */
export function TextAnswer({ q, texts, onChange, disabled }) {
  const { t } = useI18n()

  if (q.type === 'FILL_BLANK') {
    return (
      <input
        className="input text-answer"
        aria-label={t('quiz.take.yourAnswer')}
        placeholder={t('quiz.take.yourAnswer')}
        maxLength={500}
        autoComplete="off"
        value={texts[0]}
        disabled={disabled}
        onChange={(e) => onChange([e.target.value])}
      />
    )
  }

  if (q.type === 'OPEN') {
    return (
      <textarea
        className="textarea text-answer"
        aria-label={t('quiz.take.yourAnswer')}
        placeholder={t('quiz.take.yourAnswer')}
        rows={5}
        maxLength={2000}
        value={texts[0]}
        disabled={disabled}
        onChange={(e) => onChange([e.target.value])}
      />
    )
  }

  if (q.type === 'ORDERING') {
    return (
      <ol className="order-list">
        {texts.map((text, i) => (
          <li key={i} className="order-item">
            <span className="letter">{i + 1}</span>
            <span className="option-text">{text}</span>
            <button
              type="button"
              className="icon-btn"
              aria-label={t('quiz.take.moveUp', text)}
              disabled={disabled || i === 0}
              onClick={() => onChange(moveItem(texts, i, -1))}
            >
              ↑
            </button>
            <button
              type="button"
              className="icon-btn"
              aria-label={t('quiz.take.moveDown', text)}
              disabled={disabled || i === texts.length - 1}
              onClick={() => onChange(moveItem(texts, i, 1))}
            >
              ↓
            </button>
          </li>
        ))}
      </ol>
    )
  }

  return (
    <div className="match-list">
      {q.options.map((o, i) => (
        <label key={o.id} className="match-row">
          <span className="option-text">{o.text}</span>
          <span className="muted" aria-hidden="true">
            →
          </span>
          <select
            className="select"
            value={texts[i]}
            disabled={disabled}
            onChange={(e) => onChange(pickMatch(q.matches, texts, i, e.target.value))}
          >
            <option value="">{t('quiz.take.pickMatch')}</option>
            {[...new Set(q.matches)].map((m) => (
              <option key={m} value={m}>
                {m}
              </option>
            ))}
          </select>
        </label>
      ))}
    </div>
  )
}
