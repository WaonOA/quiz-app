import { FieldError } from '../components/FieldError'
import { useI18n } from '../i18n/I18nProvider'
import { hasMarkers, MAX_OPTIONS, minOptions } from './quizFormState'
import { QUESTION_TYPES } from './questionTypes'

const LETTERS = 'ABCDEF'
const IMAGE_TYPES = ['image/png', 'image/jpeg', 'image/webp', 'image/gif']
const MAX_IMAGE_BYTES = 5 * 1024 * 1024
const HINTS = {
  SINGLE_CHOICE: 'quiz.builder.js.hintSingle',
  MULTIPLE_CHOICE: 'quiz.builder.js.hintMultiple',
  TRUE_FALSE: 'quiz.builder.js.hintTrueFalse',
  FILL_BLANK: 'quiz.builder.js.hintFillBlank',
  ORDERING: 'quiz.builder.js.hintOrdering',
  MATCHING: 'quiz.builder.js.hintMatching',
  OPEN: 'quiz.builder.js.hintOpen',
  POLL: 'quiz.builder.js.hintPoll',
  SLIDE: 'quiz.builder.js.hintSlide',
}

export function QuestionEditor({ question: q, index: i, errors, imageError, onImageError, actions }) {
  const { t } = useI18n()
  const p = `questions[${i}]`
  const err = (path) => errors[`${p}.${path}`]
  const trueFalse = q.type === 'TRUE_FALSE'
  const slide = q.type === 'SLIDE'
  const multiple = q.type === 'MULTIPLE_CHOICE'
  const markers = hasMarkers(q.type)
  const isRight = (o, j) => markers && (multiple ? o.correct : q.correctIndex === j)
  const imageSrc = q.preview ?? (q.removeImage ? null : q.imageUrl)

  function pickImage(e) {
    const file = e.target.files?.[0]
    e.target.value = ''
    onImageError(undefined)
    if (!file) return
    if (!IMAGE_TYPES.includes(file.type)) return onImageError(t('quiz.builder.js.imageType'))
    if (file.size > MAX_IMAGE_BYTES) return onImageError(t('quiz.builder.js.imageTooLarge', 5))
    if (q.preview) URL.revokeObjectURL(q.preview)
    actions.change({ file, preview: URL.createObjectURL(file), removeImage: false })
  }

  function removeImage() {
    if (q.preview) URL.revokeObjectURL(q.preview)
    actions.change({ file: null, preview: null, imageUrl: null, removeImage: true })
    onImageError(undefined)
  }

  function remove() {
    const hasText = q.text.trim() !== '' || (!trueFalse && q.options.some((o) => o.text.trim() !== ''))
    if (hasText && !window.confirm(t('quiz.builder.js.removeConfirm'))) return
    actions.remove()
  }

  const fileError = imageError ?? (err('image') ? t(err('image').code, ...err('image').args) : undefined)

  return (
    <section className="card question-block" data-type={q.type}>
      <div className="question-head">
        <h3>
          <span>{t('quiz.builder.question')}</span> <span className="q-number">{i + 1}</span>
        </h3>
        <div className="row">
          <select
            className="select select-sm"
            aria-label={t('quiz.builder.questionType')}
            value={q.type}
            onChange={(e) => actions.changeType(e.target.value)}
          >
            {QUESTION_TYPES.map((type) => (
              <option key={type} value={type}>
                {t(`enum.questionType.${type}`)}
              </option>
            ))}
          </select>
          <button type="button" className="btn-danger-link" onClick={remove}>
            {t('quiz.builder.removeQuestion')}
          </button>
        </div>
      </div>

      <div className="form-group">
        <textarea
          className={`textarea${err('text') ? ' is-invalid' : ''}`}
          rows={2}
          maxLength={1000}
          placeholder={t(slide ? 'quiz.builder.slideTitle' : 'quiz.builder.questionText')}
          aria-label={t(slide ? 'quiz.builder.slideTitle' : 'quiz.builder.questionText')}
          value={q.text}
          onChange={(e) => actions.change({ text: e.target.value })}
        />
        <FieldError error={err('text')} />
      </div>

      <div className="image-field">
        {imageSrc && (
          <div className="image-preview">
            <img src={imageSrc} alt={t('quiz.builder.image.preview')} />
          </div>
        )}
        <div className="row">
          <label className="btn btn-secondary btn-sm">
            <span>{t('quiz.builder.image')}</span>
            <input type="file" className="visually-hidden" accept={IMAGE_TYPES.join(',')} onChange={pickImage} />
          </label>
          {imageSrc && (
            <button type="button" className="btn-danger-link" onClick={removeImage}>
              {t('quiz.builder.image.remove')}
            </button>
          )}
          <span className="muted small">{t('quiz.builder.image.hint', 5)}</span>
        </div>
        {fileError && <div className="field-error">{fileError}</div>}
      </div>

      <span className="label">
        {!slide && <span>{t('quiz.builder.answers')}</span>}{' '}
        <span className="muted small">
          {slide ? '' : '— '}
          {t(HINTS[q.type])}
        </span>
      </span>
      <div className="option-list">
        {q.options.map((o, j) => {
          const textError = err(`options[${j}].text`) ?? err(`options[${j}].matchText`)
          return (
            <div key={j}>
              <div className={`option-edit${isRight(o, j) ? ' is-correct' : ''}`}>
                {markers && (
                  <input
                    type={multiple ? 'checkbox' : 'radio'}
                    name={`correct-${q.key}`}
                    aria-label={t('quiz.builder.js.correctMarker', LETTERS[j])}
                    checked={multiple ? o.correct : q.correctIndex === j}
                    onChange={() => actions.setCorrect(j)}
                  />
                )}
                <span className="letter">{q.type === 'ORDERING' ? j + 1 : LETTERS[j]}</span>
                <input
                  className={`input${textError ? ' is-invalid' : ''}`}
                  maxLength={500}
                  placeholder={t('quiz.builder.answer')}
                  aria-label={t('quiz.builder.answer.label', q.type === 'ORDERING' ? j + 1 : LETTERS[j])}
                  value={trueFalse ? t(j === 0 ? 'common.answer.true' : 'common.answer.false') : o.text}
                  readOnly={trueFalse}
                  onChange={(e) => actions.setOptionText(j, e.target.value)}
                />
                {q.type === 'MATCHING' && (
                  <>
                    <span className="muted" aria-hidden="true">
                      →
                    </span>
                    <input
                      className={`input${textError ? ' is-invalid' : ''}`}
                      maxLength={500}
                      placeholder={t('quiz.builder.match')}
                      aria-label={t('quiz.builder.match.label', LETTERS[j])}
                      value={o.matchText}
                      onChange={(e) => actions.setMatchText(j, e.target.value)}
                    />
                  </>
                )}
                {isRight(o, j) && <span className="correct-label">{t('quiz.builder.correct')}</span>}
                {!trueFalse && (
                  <button
                    type="button"
                    className="icon-btn"
                    aria-label={t('quiz.builder.removeAnswer')}
                    disabled={q.options.length <= minOptions(q.type)}
                    onClick={() => actions.removeOption(j)}
                  >
                    ×
                  </button>
                )}
              </div>
              <FieldError error={textError} />
            </div>
          )
        })}
      </div>
      {!trueFalse && minOptions(q.type) > 0 && (
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={q.options.length >= MAX_OPTIONS}
          onClick={actions.addOption}
        >
          + {t('quiz.builder.addAnswer')}
        </button>
      )}
      <FieldError error={err('correctIndex')} />
      <FieldError error={err('options')} />

      <div className="form-group explanation-field">
        <label htmlFor={`explanation-${q.key}`}>
          {t(slide ? 'quiz.builder.slideText' : 'quiz.builder.explanation')}
        </label>
        <textarea
          id={`explanation-${q.key}`}
          className={`textarea${err('explanation') ? ' is-invalid' : ''}`}
          rows={slide ? 6 : 2}
          maxLength={1000}
          placeholder={slide ? '' : t('quiz.builder.explanation.placeholder')}
          value={q.explanation ?? ''}
          onChange={(e) => actions.change({ explanation: e.target.value })}
        />
        <FieldError error={err('explanation')} />
      </div>

      <div className="timer-input" style={{ marginTop: 12 }} hidden={slide}>
        <span className="muted small">{t('quiz.builder.timeLimit')}</span>
        <input
          className={`input${err('timeLimitSeconds') ? ' is-invalid' : ''}`}
          type="number"
          min={10}
          max={300}
          step={5}
          aria-label={t('quiz.builder.timeLimit.aria')}
          value={Number.isNaN(q.timeLimitSeconds) ? '' : q.timeLimitSeconds}
          onChange={(e) => actions.change({ timeLimitSeconds: e.target.valueAsNumber })}
        />
        <span className="muted small">{t('quiz.builder.seconds')}</span>
      </div>
      <FieldError error={err('timeLimitSeconds')} />
    </section>
  )
}
