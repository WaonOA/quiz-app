import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { ChoiceOptions } from '../components/ChoiceOptions'
import { GeneralErrors } from '../components/FieldError'
import { toFormErrors } from '../components/formErrors'
import { useI18n } from '../i18n/I18nProvider'
import { ErrorPage } from './ErrorPage'
import { usePageTitle } from '../hooks/usePageTitle'
import { PageStatus } from '../components/QueryStatus'

/** Learning a card set: every term is first chosen among options, then typed from memory. */
export function LearnPage() {
  const { id } = useParams()
  const { t } = useI18n()
  const query = useQuery({
    queryKey: ['learn', id],
    queryFn: () => api(`/card-sets/${id}/learn`),
    gcTime: 0,
    // Otherwise coming back to the tab would replace the answer being read with the next question.
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  })
  const { data, error, refetch, dataUpdatedAt } = query
  usePageTitle(t('learn.title'))
  const restart = useMutation({
    mutationFn: () => api(`/card-sets/${id}/learn`, { method: 'DELETE' }),
    onSuccess: () => refetch(),
  })
  if (error instanceof ApiError) return <ErrorPage status={error.status} code={error.body?.code} />
  if (!data) return <PageStatus query={query} />

  return (
    <main className="container container-narrow take-page review-page">
      <div className="page-header">
        <div>
          <Link className="small" to={`/sets/${id}`}>
            ← {data.title}
          </Link>
          <h1>{t('learn.title')}</h1>
          <p className="muted">{t('learn.hint')}</p>
        </div>
      </div>
      <div className="learn-progress">
        {/* Half of the way is recognizing a term, the other half is typing it. */}
        <progress max={data.total * 2} value={data.learned * 2 + data.recognized} aria-label={t('learn.title')} />
        <p className="muted small">
          {t('learn.progress', data.total - data.learned - data.recognized, data.recognized, data.learned)}
        </p>
      </div>
      {data.question ? (
        <LearnQuestion key={dataUpdatedAt} setId={id} q={data.question} onNext={refetch} />
      ) : (
        <div className="empty-state">
          <h2>{t('learn.done')}</h2>
          <button
            type="button"
            className="btn btn-secondary"
            disabled={restart.isPending}
            onClick={() => restart.mutate()}
          >
            {t('cards.restart')}
          </button>
          <Link className="btn btn-primary" to="/sets">
            {t('sets.title')}
          </Link>
        </div>
      )}
    </main>
  )
}

function LearnQuestion({ setId, q, onNext }) {
  const { t } = useI18n()
  const [selected, setSelected] = useState([])
  const [typed, setTyped] = useState('')
  const choice = q.options.length > 0
  const send = useMutation({
    mutationFn: (answer) => api(`/card-sets/${setId}/learn`, { method: 'POST', json: { cardId: q.cardId, answer } }),
  })
  const result = send.data
  const locked = send.isPending || Boolean(result)
  const answer = choice ? (q.options[selected[0]] ?? '') : typed
  const ready = answer.trim() !== ''

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault()
        if (result) void onNext()
        else if (ready && !locked) send.mutate(answer)
      }}
    >
      {send.isError && <GeneralErrors errors={toFormErrors(send.error)} />}
      <section className="take-question">
        <p className="muted small">{t('sets.definition')}</p>
        <div className="question-text" id="question-text">
          {q.definition}
        </div>
        <p className="muted select-hint">{t(choice ? 'learn.choose' : 'learn.type')}</p>
        {choice ? (
          <ChoiceOptions
            q={{ type: 'SINGLE_CHOICE', options: q.options.map((text, i) => ({ id: i, letter: 'ABCD'[i], text })) }}
            selected={selected}
            onToggle={(i) => setSelected([i])}
            disabled={locked}
            correctIds={result && [q.options.indexOf(result.term)]}
          />
        ) : (
          <input
            className="input text-answer"
            aria-labelledby="question-text"
            placeholder={t('sets.term')}
            maxLength={200}
            autoComplete="off"
            autoCapitalize="none"
            spellCheck={false}
            autoFocus
            value={typed}
            readOnly={locked}
            onChange={(e) => setTyped(e.target.value)}
          />
        )}
      </section>
      {result && (
        <div className={`review-result ${result.correct ? 'right' : 'wrong'}`} role="status">
          <strong>{t(result.correct ? 'result.status.correct' : 'result.status.incorrect')}.</strong>{' '}
          {t(result.learned ? 'learn.isLearned' : result.correct ? 'learn.typeNext' : 'learn.again')}
          {!result.correct && (
            <p>
              {t('result.correctAnswer')} <strong>{result.term}</strong>
            </p>
          )}
        </div>
      )}
      <div className="take-actions">
        {result ? (
          <span />
        ) : (
          <button type="button" className="btn btn-secondary" disabled={locked} onClick={() => send.mutate('')}>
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
