import { useI18n } from '../i18n/I18nProvider'
import { answerText } from '../utils/answers'

/**
 * The options of a choice question as big radio buttons or checkboxes, labelled by #question-text.
 * `correctIds` is given after the answer: the right options and a wrong pick are then coloured.
 */
export function ChoiceOptions({ q, selected, onToggle, disabled, correctIds }) {
  const { t } = useI18n()
  const multiple = q.type === 'MULTIPLE_CHOICE'
  const trueFalse = q.type === 'TRUE_FALSE'
  const mark = (id, checked) => {
    if (!correctIds) return checked ? ' selected' : ''
    return correctIds.includes(id) ? ' correct' : checked ? ' incorrect' : ''
  }
  return (
    <div
      className={`options${trueFalse ? ' options-tf' : ''}${correctIds ? ' answered' : ''}`}
      role={multiple ? 'group' : 'radiogroup'}
      aria-labelledby="question-text"
    >
      {q.options.map((o) => {
        const checked = selected.includes(o.id)
        return (
          <label key={o.id} className={`radio-option${multiple ? ' checkbox-option' : ''}${mark(o.id, checked)}`}>
            <input
              type={multiple ? 'checkbox' : 'radio'}
              name="optionId"
              value={o.id}
              checked={checked}
              disabled={disabled}
              onChange={() => onToggle(o.id)}
            />
            {!trueFalse && <span className="letter">{o.letter}</span>}
            <span className="option-text">{answerText(t, q.type, o)}</span>
          </label>
        )
      })}
    </div>
  )
}
