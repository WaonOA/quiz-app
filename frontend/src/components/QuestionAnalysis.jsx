import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { api } from '../api/client'
import { useI18n } from '../i18n/I18nProvider'
import { answerLabel, textsLabel } from '../utils/answers'

const TAGS = { EASY: 'tag-easy', HARD: 'tag-hard', NORMAL: 'tag-success', UNKNOWN: 'tag-muted' }

/** Which questions are too easy or too hard, and the wrong answer students give most often. */
export function QuestionAnalysis({ quizId, period }) {
  const { t, tp } = useI18n()
  const { data } = useQuery({
    queryKey: ['statistics', 'questions', quizId, period],
    queryFn: () => api(`/statistics/quizzes/${quizId}/questions?period=${period}`),
    placeholderData: keepPreviousData,
  })
  if (!data) return null
  const count = (difficulty) => data.filter((q) => q.difficulty === difficulty).length

  return (
    <section className="question-analysis">
      <h2>{t('analysis.title')}</h2>
      {data.length === 0 ? (
        <div className="empty-state">
          <p>{t('stats.hardest.empty')}</p>
        </div>
      ) : (
        <>
          <p className="muted small">
            {t('analysis.summary', count('HARD'), count('EASY'))} {t('analysis.hint')}
          </p>
          <ul className="analysis-list">
            {data.map((q) => (
              <li key={q.questionId}>
                <div className="analysis-head">
                  <strong>{q.text}</strong>
                  <span className={`tag ${TAGS[q.difficulty]}`}>{t(`analysis.difficulty.${q.difficulty}`)}</span>
                </div>
                <div className="pct-bar">
                  <div className="track">
                    <div className="fill" style={{ width: `${q.correctPercent}%` }} />
                  </div>
                  <span className="small nowrap">
                    {t('analysis.correct', q.correctPercent)}{' '}
                    <span className="muted">· {tp('plural.answers', q.answers)}</span>
                  </span>
                </div>
                {q.topWrong && (
                  <p className="small analysis-wrong">
                    {t('analysis.topWrong')}{' '}
                    <strong>
                      {q.topWrong.option
                        ? answerLabel(t, q.type, q.topWrong.option)
                        : textsLabel(q.type, q.topWrong.texts)}
                    </strong>{' '}
                    <span className="muted">({share(q.topWrong.count, q.answers)})</span>
                  </p>
                )}
                {q.options.length > 0 && (
                  <details className="small">
                    <summary>{t('analysis.options')}</summary>
                    <ul className="analysis-options">
                      {q.options.map((o) => (
                        <li key={o.id}>
                          <span className={o.correct ? 'status-correct' : undefined}>
                            {answerLabel(t, q.type, o)} {o.correct && '✓'}
                          </span>
                          <span className="muted">{share(o.count, q.answers)}</span>
                        </li>
                      ))}
                      {q.skipped > 0 && (
                        <li>
                          <span className="muted">{t('result.noAnswer')}</span>
                          <span className="muted">{share(q.skipped, q.answers)}</span>
                        </li>
                      )}
                    </ul>
                  </details>
                )}
              </li>
            ))}
          </ul>
        </>
      )}
    </section>
  )
}

/** "3 · 60%" */
const share = (count, total) => `${count} · ${Math.round((count * 100) / total)}%`
