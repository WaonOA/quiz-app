import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { Navigate, useNavigate, useParams, useSearchParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { ChoiceOptions } from '../components/ChoiceOptions'
import { TextAnswer } from '../components/TextAnswer'
import { useCountdown } from '../hooks/useCountdown'
import { useI18n } from '../i18n/I18nProvider'
import { initialTexts, isTextType, textsReady } from '../utils/answers'
import { clock } from '../utils/duration'
import { usePageTitle } from '../hooks/usePageTitle'
import { PageStatus } from '../components/QueryStatus'

export function QuizTakePage() {
  const { id } = useParams()
  const [params] = useSearchParams()
  const code = params.get('code')
  const { t } = useI18n()
  const take = useQuery({
    queryKey: ['take', id, code],
    queryFn: () => api(`/quizzes/${id}/take${code ? `?code=${encodeURIComponent(code)}` : ''}`),
    gcTime: 0,
    refetchOnWindowFocus: false,
  })

  usePageTitle(take.data?.question?.quizTitle)
  const leftCount = useLeftPage(take.data?.question?.attemptId)

  if (take.error instanceof ApiError) {
    const { body } = take.error
    return (
      <main className="container error-page">
        <div className="error-illustration" aria-hidden="true">
          ⚠️
        </div>
        <h1>{t('error.generic.title')}</h1>
        <p className="muted">{t(body.code, ...body.args)}</p>
      </main>
    )
  }
  if (!take.data) return <PageStatus query={take} />
  if (take.data.finishedAttemptId) return <Navigate to={`/attempts/${take.data.finishedAttemptId}`} replace />
  if (!take.data.question) return null
  return <QuestionScreen key={take.data.question.questionId} q={take.data.question} leftCount={leftCount} />
}

/** Tells the server each time the student leaves the page (another tab or app) during the attempt; the count so far. */
function useLeftPage(attemptId) {
  const [count, setCount] = useState(0)
  useEffect(() => {
    if (!attemptId) return
    function onChange() {
      if (document.visibilityState !== 'hidden') return
      api(`/attempts/${attemptId}/left`, { method: 'POST' })
        .then((r) => setCount(r.leftPageCount))
        .catch(() => {
          // Not counted this time; the quiz itself goes on.
        })
    }
    document.addEventListener('visibilitychange', onChange)
    return () => document.removeEventListener('visibilitychange', onChange)
  }, [attemptId])
  return count
}

function QuestionScreen({ q, leftCount }) {
  const { t, tp } = useI18n()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [selected, setSelected] = useState([])
  const [texts, setTexts] = useState(() => initialTexts(q))
  const [sending, setSending] = useState(false)
  const [timedOut, setTimedOut] = useState(false)
  const [error, setError] = useState(null)
  const sent = useRef(false)
  const multiple = q.type === 'MULTIPLE_CHOICE'
  const typed = isTextType(q.type)
  const slide = q.type === 'SLIDE'
  const ready = slide || (typed ? textsReady(texts) : selected.length > 0)
  const last = q.number === q.total

  async function send(answer) {
    if (sent.current) return
    sent.current = true
    setSending(true)
    try {
      const result = await api(`/quizzes/${q.quizId}/take`, {
        method: 'POST',
        json: { attemptId: q.attemptId, questionId: q.questionId, ...answer },
      })
      if (result.finished) navigate(`/attempts/${result.attemptId}`, { replace: true })
      else await queryClient.invalidateQueries({ queryKey: ['take'] })
    } catch (e) {
      sent.current = false
      setSending(false)
      setError(e instanceof ApiError ? t(e.body.code, ...e.body.args) : t('error.generic.text'))
    }
  }

  const left = useCountdown(
    q.remainingSeconds,
    () => {
      if (slide) return
      // Time is over: the answer counts as empty, whatever is selected.
      setTimedOut(true)
      setSelected([])
      void send({ optionIds: [] })
    },
    q.questionId,
  )

  function toggle(optionId) {
    if (sent.current) return
    setSelected((s) =>
      multiple ? (s.includes(optionId) ? s.filter((x) => x !== optionId) : [...s, optionId]) : [optionId],
    )
  }

  // Keyboard shortcuts: 1–6 or A–F pick (or toggle) an option.
  const toggleRef = useRef(toggle)
  toggleRef.current = toggle
  useEffect(() => {
    if (typed) return
    function onKey(e) {
      if (e.ctrlKey || e.metaKey || e.altKey) return
      const target = e.target
      if (target instanceof HTMLInputElement && target.type !== 'radio' && target.type !== 'checkbox') return
      if (target instanceof HTMLTextAreaElement) return
      const key = e.key.toLowerCase()
      let index = '123456'.indexOf(key)
      if (index < 0) index = 'abcdef'.indexOf(key)
      const option = q.options[index]
      if (index >= 0 && option) toggleRef.current(option.id)
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [q.options, typed])

  async function exit() {
    if (!window.confirm(t('quiz.take.js.exitConfirm'))) return
    sent.current = true
    try {
      await api(`/attempts/${q.attemptId}/exit`, { method: 'POST' })
    } catch {
      // Leaving matters more than the server's answer: an unfinished attempt simply stays unfinished.
    }
    navigate('/dashboard')
  }

  const progress = Math.round(((q.number - 1) * 100) / q.total)
  const hint = timedOut
    ? t('quiz.take.js.timeUp')
    : typed || selected.length === 0
      ? ''
      : multiple
        ? `✓ ${t('quiz.take.js.selectedMany', tp('plural.answers', selected.length))}`
        : `✓ ${t('quiz.take.js.selected')}`

  return (
    <main className="container take-page">
      <div className="take-top">
        <div>
          <h1>{q.quizTitle}</h1>
          <p className="muted">{tp('plural.questions', q.total)}</p>
          <p className={`small take-watch${leftCount ? ' warn' : ' muted'}`} role={leftCount ? 'status' : undefined}>
            {leftCount ? t('quiz.take.leftNotice', leftCount) : t('quiz.take.leaveWarning')}
          </p>
        </div>
        <button type="button" className="btn btn-secondary" onClick={() => void exit()}>
          {t('quiz.take.exit')}
        </button>
      </div>

      <div className="take-body">
        <div className="take-progress-row">
          <span>{t('quiz.take.questionOf', q.number, q.total)}</span>
          <span
            hidden={slide}
            className={`timer${left <= 5 ? ' warning' : ''}`}
            role="timer"
            aria-label={t('quiz.take.timeLeft')}
          >
            <span>{clock(left)}</span> <span className="muted">{t('quiz.take.remaining')}</span>
          </span>
        </div>
        <div
          className="progress"
          role="progressbar"
          aria-valuenow={progress}
          aria-valuemin={0}
          aria-valuemax={100}
          aria-label={t('quiz.take.progress')}
        >
          <div className="progress-bar" style={{ width: `${progress}%` }} />
        </div>

        <form
          onSubmit={(e) => {
            e.preventDefault()
            // After the time is up, Next retries the empty answer if sending it failed.
            if (timedOut) void send({ optionIds: [] })
            else if (ready) void send(typed ? { texts } : { optionIds: selected })
          }}
        >
          {error && (
            <div className="alert alert-error" role="alert">
              {error}
            </div>
          )}
          <section className="take-question">
            {q.imageUrl && <img className="question-image" src={q.imageUrl} alt={t('quiz.take.imageAlt')} />}
            <div className="question-text" id="question-text">
              {q.text}
            </div>
            {slide && q.body && <p className="slide-body">{q.body}</p>}
            <p className="muted select-hint" hidden={slide}>
              {!slide &&
                t(typed ? `quiz.take.hint.${q.type}` : multiple ? 'quiz.take.selectAll' : 'quiz.take.selectOne')}
            </p>
            {typed && <TextAnswer q={q} texts={texts} onChange={setTexts} disabled={sending || timedOut} />}
            {!typed && !slide && <ChoiceOptions q={q} selected={selected} onToggle={toggle} disabled={sending} />}
          </section>

          <div className="take-actions">
            <div>
              <div className="answer-hint" aria-live="polite" style={timedOut ? { color: 'var(--error)' } : undefined}>
                {hint}
              </div>
              {!typed && !slide && <span className="muted small keyboard-hint">{t('quiz.take.keyboardHint')}</span>}
            </div>
            <button
              type="submit"
              className={`btn btn-primary btn-wide${sending ? ' is-loading' : ''}`}
              disabled={sending || (!timedOut && !ready)}
            >
              {t(last ? 'quiz.take.finish' : 'quiz.take.next')}
            </button>
          </div>
        </form>
      </div>
    </main>
  )
}
