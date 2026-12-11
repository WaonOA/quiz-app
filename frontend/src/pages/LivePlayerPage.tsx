import { useQuery } from '@tanstack/react-query'
import { useReducer, useRef } from 'react'
import { Link, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import type { LiveSessionInfo } from '../api/types'
import { useAuth } from '../auth/AuthProvider'
import { useI18n } from '../i18n/I18nProvider'
import { ConnectionBadge, counterText, Podium, useOptionText, useToast } from '../live/LiveParts'
import type {
  AnswerAck, FinishedMessage, LiveError, LiveState, LobbyMessage, PersonalFinal, PersonalResult, QuestionMessage,
  RevealMessage,
} from '../live/liveTypes'
import { initialPlayer, playerReducer } from '../live/playerReducer'
import { useLiveCountdown } from '../live/useLiveCountdown'
import { useLiveSocket } from '../live/useLiveSocket'
import { ErrorPage } from './ErrorPage'

export function LivePlayerPage() {
  const { id } = useParams()
  const info = useQuery({ queryKey: ['live', id, 'player'], queryFn: () => api<LiveSessionInfo>(`/live/${id}/player`) })
  if (info.error instanceof ApiError) return <ErrorPage status={info.error.status === 403 ? 403 : 404} />
  if (!info.data) return null
  return <PlayerGame info={info.data} />
}

function formatSeconds(ms: number): string {
  const s = Math.ceil(ms / 1000)
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`
}

function PlayerGame({ info }: { info: LiveSessionInfo }) {
  const { t, tp } = useI18n()
  const { user } = useAuth()
  const me = user?.fullName
  const optionText = useOptionText()
  const toast = useToast()
  const [s, dispatch] = useReducer(playerReducer, initialPlayer)
  const stateRef = useRef(s)
  stateRef.current = s
  const id = info.sessionId
  const topic = (name: string) => `/topic/live/${id}/${name}`

  const { status, send } = useLiveSocket(
    {
      [topic('lobby')]: (lobby: LobbyMessage) => dispatch({ type: 'lobby', lobby }),
      [topic('question')]: (question: QuestionMessage) => dispatch({ type: 'question', question }),
      [topic('reveal')]: (reveal: RevealMessage) => dispatch({ type: 'reveal', reveal }),
      [topic('finished')]: (finished: FinishedMessage) => dispatch({ type: 'finished', finished }),
      '/user/queue/live/state': (state: LiveState) => dispatch({ type: 'state', state }),
      '/user/queue/live/answer-ack': (ack: AnswerAck) => dispatch({ type: 'ack', ack }),
      '/user/queue/live/result': (personal: PersonalResult) => dispatch({ type: 'personal', personal }),
      '/user/queue/live/final': (final: PersonalFinal) => dispatch({ type: 'final', final }),
      '/user/queue/live/error': (e: LiveError) => {
        const code = e?.code || 'live.error.generic'
        toast.show(t(code), true)
        dispatch({ type: 'error', code })
      },
    },
    // join is idempotent: on every (re)connect it also sends back the current state.
    (sendNow) => sendNow(`/app/live/${id}/join`),
  )

  const { left, total } = useLiveCountdown(s.screen === 'QUESTION' ? s.question : null, () => dispatch({ type: 'timeUp' }))

  function sendAnswer(optionIds: number[]) {
    const current = stateRef.current
    if (!current.question || current.answered || current.timeUp || optionIds.length === 0) return
    if (send(`/app/live/${id}/answer`, { questionId: current.question.questionId, optionIds })) dispatch({ type: 'sent' })
    else toast.show(t('live.js.notConnected'), true)
  }

  function choose(optionId: number) {
    const current = stateRef.current
    if (!current.question || current.answered || current.timeUp) return
    dispatch({ type: 'choose', optionId })
    if (current.question.type !== 'MULTIPLE_CHOICE') sendAnswer([optionId])
  }

  const q = s.question
  const locked = s.answered || s.timeUp
  const multiple = q?.type === 'MULTIPLE_CHOICE'
  const warning = left <= 5000

  // Final screen: own place from the personal message, or found in the leaderboard by name.
  const mine = s.personalFinal ??
    (() => {
      const entry = s.finished?.leaderboard.find((e) => e.nickname === me)
      return entry ? { place: entry.place, score: entry.score, participants: s.finished!.leaderboard.length } : null
    })()

  const correctText = q && s.reveal
    ? q.options
        .filter((o) => s.reveal!.correctOptionIds.includes(o.id))
        .map((o) => (q.type === 'TRUE_FALSE' ? '' : `${o.letter}. `) + optionText(q, o))
        .join(', ')
    : ''

  const p = s.personal
  const badge = !p
    ? { text: '…', className: 'result-badge', hint: '' }
    : !p.eligible
      ? { text: t('live.js.nextIsYours'), className: 'result-badge', hint: t('live.js.joinedDuring') }
      : p.correct
        ? { text: t('live.js.correctPoints', p.points), className: 'result-badge correct', hint: t('live.js.niceAndFast') }
        : { text: t('live.js.incorrect'), className: 'result-badge incorrect', hint: t(p.answered ? 'live.js.noPoints' : 'live.js.noAnswer') }

  return (
    <main className="container container-narrow live">
      <div className="live-topbar">
        <div className="row">
          <span className="tag tag-live">{t('common.live')}</span>
          <strong>{info.quizTitle}</strong>
        </div>
        <ConnectionBadge status={status} />
      </div>

      {s.screen === 'LOBBY' && (
        <section className="live-screen center">
          <div className="pin-panel">
            <h1>{t('live.player.joined')}</h1>
            <p className="muted big-hint">
              <span className="spinner" aria-hidden="true" /> <span>{t('live.player.waitingHost')}</span>
            </p>
          </div>
          <h3>
            <span>{t('live.players')}</span> <span className="count-badge">{s.lobby.count}</span>
          </h3>
          <ul className="player-list" aria-live="polite">
            {s.lobby.participants.map((pl) => (
              <li key={pl.id} className={`player-chip${pl.nickname === me ? ' me' : ''}`}>
                {pl.nickname}
              </li>
            ))}
          </ul>
        </section>
      )}

      {s.screen === 'LATE' && (
        <section className="live-screen center">
          <div className="pin-panel">
            <h2>{t('live.player.late.title')}</h2>
            <p className="muted big-hint">
              <span className="spinner" aria-hidden="true" /> <span>{t('live.player.late.text')}</span>
            </p>
          </div>
        </section>
      )}

      {s.screen === 'QUESTION' && q && (
        <section className="live-screen">
          <div className="live-q-head">
            <span className="muted">{counterText(t, q)}</span>
            <span className="spacer" />
            <div className={`timer${warning ? ' warning' : ''}`} role="timer">
              <span>{formatSeconds(left)}</span>
            </div>
          </div>
          <div className="timer-bar">
            <div className={`timer-fill${warning ? ' warning' : ''}`} style={{ width: `${total ? (left / total) * 100 : 0}%` }} />
          </div>
          {q.imageUrl && <img className="question-image" src={q.imageUrl} alt={t('quiz.take.imageAlt')} />}
          <h2 className="live-question-text">{q.text}</h2>
          {multiple && <p className="muted select-hint">{t('quiz.take.selectAll')}</p>}
          <div className={`live-choices${q.type === 'TRUE_FALSE' ? ' tf' : ''}${multiple ? ' multi' : ''}`}>
            {q.options.map((o) => {
              const selected = s.selected.includes(o.id)
              return (
                <button key={o.id} type="button" className={`live-choice${selected ? ' selected' : ''}`}
                  aria-pressed={multiple ? selected : undefined} disabled={locked} onClick={() => choose(o.id)}>
                  {q.type !== 'TRUE_FALSE' && <span className="letter">{o.letter}</span>}
                  <span className="option-text">{optionText(q, o)}</span>
                </button>
              )
            })}
          </div>
          {multiple && (
            <button type="button" className="btn btn-primary btn-block" disabled={locked || s.selected.length === 0}
              onClick={() => sendAnswer(s.selected)}>
              {t('live.player.submit')}
            </button>
          )}
          {s.status && (
            <div className={`answer-status${s.status.error ? ' error' : ''}`} role="status" aria-live="polite">
              {s.status.check ? '✓ ' : ''}
              {t(s.status.key)}
            </div>
          )}
        </section>
      )}

      {s.screen === 'REVEAL' && (
        <section className="live-screen center">
          <div className={badge.className} role="status" aria-live="polite">
            {badge.text}
          </div>
          <p className="big-hint">{badge.hint}</p>
          <div className="stat-grid">
            <div className="stat-block">
              <div className="stat-label">{t('live.player.yourScore')}</div>
              <div className="stat-value primary">{p?.score ?? 0}</div>
            </div>
            <div className="stat-block">
              <div className="stat-label">{t('live.player.place')}</div>
              <div className="stat-value">{p && p.place > 0 ? t('live.js.placeOf', p.place, p.participants) : '–'}</div>
            </div>
            <div className="stat-block">
              <div className="stat-label">{t('result.correctAnswer')}</div>
              <div className="stat-value small-value">{correctText || '–'}</div>
            </div>
          </div>
          <p className="muted">
            <span className="spinner" aria-hidden="true" /> <span>{t('live.player.waitingNext')}</span>
          </p>
        </section>
      )}

      {s.screen === 'FINISHED' && (
        <section className="live-screen center">
          <div className="muted">{t('live.player.gameOver')}</div>
          {mine && (
            <>
              <div className="final-place">#{mine.place}</div>
              <p className="big-hint">
                {tp('plural.points', mine.score)} · {t('live.js.placeOf', mine.place, mine.participants)}
              </p>
            </>
          )}
          <Podium entries={s.finished?.leaderboard ?? []} />
          <Link className="btn btn-primary" to="/dashboard">
            {t('common.backToDashboard')}
          </Link>
        </section>
      )}
      {toast.node}
    </main>
  )
}
