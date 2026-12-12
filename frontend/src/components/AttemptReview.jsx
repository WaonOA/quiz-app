import { useI18n } from '../i18n/I18nProvider'
import { answerLabel, textsLabel } from '../utils/answers'
import { clock } from '../utils/duration'

/** Score, correct / incorrect counts and time of one completed attempt. */
export function AttemptScore({ result, title }) {
  const { t } = useI18n()
  const total = result.correctCount + result.incorrectCount
  return (
    <>
      <div className="muted small">{title}</div>
      <div className="result-score">{result.scorePercent}%</div>
      <p className="muted small">{t('result.ofCorrect', result.correctCount, total)}</p>
      <dl className="result-facts">
        <div>
          <dt>{t('result.correct')}</dt>
          <dd>{result.correctCount}</dd>
        </div>
        <div>
          <dt>{t('result.incorrect')}</dt>
          <dd>{result.incorrectCount}</dd>
        </div>
        <div>
          <dt>{t('result.timeSpent')}</dt>
          <dd>{clock(result.timeSpentSeconds)}</dd>
        </div>
      </dl>
    </>
  )
}

/** Every question of a completed attempt with the chosen and the right answers. */
export function AttemptReview({ items, answerTitle }) {
  const { t } = useI18n()
  // Choice types come as options, the others as texts.
  const list = (answers, texts, type) =>
    texts?.length ? textsLabel(type, texts) : answers.map((o) => answerLabel(t, type, o)).join(', ')
  return (
    <section className="result-review">
      <h2>{t('result.review')}</h2>
      <div className="table-wrap">
        <table className="table">
          <thead>
            <tr>
              <th colSpan={2}>{t('result.col.question')}</th>
              <th>{answerTitle}</th>
              <th>{t('result.col.result')}</th>
            </tr>
          </thead>
          <tbody>
            {items.map((item) => (
              <tr key={item.number}>
                <td className="muted review-num">{String(item.number).padStart(2, '0')}</td>
                <td>
                  {item.imageUrl && <img className="review-thumb" src={item.imageUrl} alt={t('quiz.take.imageAlt')} />}
                  <span>{item.questionText}</span>
                </td>
                <td>
                  {item.selectedAnswers.length === 0 && !item.givenTexts?.length ? (
                    <span className="status-incorrect">{t('result.noAnswer')}</span>
                  ) : (
                    <span className="given-answer">{list(item.selectedAnswers, item.givenTexts, item.type)}</span>
                  )}
                  {!item.correct && item.graded !== false && (
                    <div className="muted small">
                      {t(item.correctAnswers.length > 1 ? 'result.correctAnswers' : 'result.correctAnswer')}{' '}
                      <span>{list(item.correctAnswers, item.correctTexts, item.type)}</span>
                    </div>
                  )}
                  {item.explanation && (
                    <p className="explanation small">
                      <strong>{t('result.explanation')}</strong> {item.explanation}
                    </p>
                  )}
                </td>
                <td className={item.correct ? 'status-correct' : 'muted'}>
                  {t(
                    item.graded === false
                      ? 'result.status.notGraded'
                      : item.correct
                        ? 'result.status.correct'
                        : 'result.status.incorrect',
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  )
}
