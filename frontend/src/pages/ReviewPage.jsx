import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { api, ApiError } from '../api/client'
import { ChoiceOptions } from '../components/ChoiceOptions'
import { TextAnswer } from '../components/TextAnswer'
import { useI18n } from '../i18n/I18nProvider'
import { initialTexts, isTextType, textsLabel, textsReady } from '../utils/answers'
import { day } from '../utils/date'
import { usePageTitle } from '../hooks/usePageTitle'
import { PageStatus } from '../components/QueryStatus'

/** Training on one's own mistakes: one question after another while any is due. */
export function ReviewPage() {
  const { t, lang } = useI18n()
  const query = useQuery({
    queryKey: ['review', 'next'],
    queryFn: () => api('/review'),
    gcTime: 0,
    // Otherwise coming back to the tab would replace the answer being read with the next question.
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  })
  const { data, refetch, dataUpdatedAt } = query
  usePageTitle(t('review.title'))
  if (!data) return <PageStatus query={query} />

  return (
    <main className="container container-narrow take-page review-page">
      <div className="page-header">
        <div>
          <h1>{t('review.title')}</h1>
          <p className="muted">{t('review.hint')}</p>
        </div>
      </div>
      <dl className="result-facts review-facts">
        <div>
          <dt>{t('review.due')}</dt>
          <dd>{data.due}</dd>
        </div>
        <div>
          <dt>{t('review.learning')}</dt>
          <dd>{data.learning}</dd>
        </div>
        <div>
          <dt>{t('review.learned')}</dt>
          <dd>{data.learned}</dd>
        </div>
      </dl>
      {data.question ? (
        <ReviewQuestion key={dataUpdatedAt} q={data.question} onNext={refetch} />
      ) : (
        <div className="empty-state">
          <h2>{t(data.learning || data.learned ? 'review.done' : 'review.empty')}</h2>
          <p>{data.nextDue ? t('review.nextDue', day(lang, data.nextDue)) : t('review.emptyHint')}</p>
          <Link className="btn btn-primary" to="/dashboard">
            {t('common.backToDashboard')}
          </Link>
        </div>
      )}
    </main>
  )
}

function ReviewQuestion({ q, onNext }) {
  const { t, lang } = useI18n()
  const [selected, setSelected] = useState([])
  const [texts, setTexts] = useState(() => initialTexts(q))
  const typed = isTextType(q.type)
  const multiple = q.type === 'MULTIPLE_CHOICE'
  const send = useMutation({
    mutationFn: (answer) => api('/review', { method: 'POST', json: { questionId: q.questionId, ...answer } }),
  })
  const result = send.data
  const locked = send.isPending || Boolean(result)
  const ready = typed ? textsReady(texts) : selected.length > 0

  function toggle(id) {
    if (locked) return
    setSelected((s) => (multiple ? (s.includes(id) ? s.filter((x) => x !== id) : [...s, id]) : [id]))
  }

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault()
        if (result) void onNext()
        else if (ready && !locked) send.mutate(typed ? { texts } : { optionIds: selected })
      }}
    >
      {send.isError && (
        <div className="alert alert-error" role="alert">
          {send.error instanceof ApiError ? t(send.error.body.code, ...send.error.body.args) : t('error.generic.text')}
        </div>
      )}
      <section className="take-question">
        <p className="muted small">{q.quizTitle}</p>
        {q.imageUrl && <img className="question-image" src={q.imageUrl} alt={t('quiz.take.imageAlt')} />}
        <div className="question-text" id="question-text">
          {q.text}
        </div>
        <p className="muted select-hint">
          {t(typed ? `quiz.take.hint.${q.type}` : multiple ? 'quiz.take.selectAll' : 'quiz.take.selectOne')}
        </p>
        {typed ? (
          <TextAnswer q={q} texts={texts} onChange={setTexts} disabled={locked} />
        ) : (
          <ChoiceOptions
            q={q}
            selected={selected}
            onToggle={toggle}
            disabled={locked}
            correctIds={result?.correctOptionIds}
          />
        )}
      </section>
      {result && (
        <div className={`review-result ${result.correct ? 'right' : 'wrong'}`} role="status">
          <strong>{t(result.correct ? 'result.status.correct' : 'result.status.incorrect')}.</strong>{' '}
          {result.learned
            ? t('review.isLearned')
            : result.correct
              ? t('review.comesBack', day(lang, result.nextDue))
              : t('review.again')}
          {!result.correct && result.correctTexts.length > 0 && (
            <p>
              {t('result.correctAnswer')} <strong>{textsLabel(q.type, result.correctTexts)}</strong>
            </p>
          )}
          {result.explanation && (
            <p className="explanation small">
              <strong>{t('result.explanation')}</strong> {result.explanation}
            </p>
          )}
        </div>
      )}
      <div className="take-actions">
        {result ? (
          <span />
        ) : (
          <button
            type="button"
            className="btn btn-secondary"
            disabled={locked}
            onClick={() => send.mutate({ optionIds: [] })}
          >
            {t('review.dontKnow')}
          </button>
        )}
        <button type="submit" className="btn btn-primary btn-wide" disabled={!result && (!ready || locked)}>
          {t(result ? 'quiz.take.next' : 'review.check')}
        </button>
      </div>
    </form>
  )
}
