import { useQuery } from '@tanstack/react-query'
import { useReducer } from 'react'
import { Link, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import type { LiveSessionInfo } from '../api/types'
import { useI18n } from '../i18n/I18nProvider'
import { hostReducer, initialHost } from '../live/hostReducer'
import { ConnectionBadge, counterText, Leaderboard, Podium, useOptionText, useToast } from '../live/LiveParts'
import type { FinishedMessage, LiveError, LiveState, LobbyMessage, ProgressMessage, QuestionMessage, RevealMessage } from '../live/liveTypes'
import { useLiveCountdown } from '../live/useLiveCountdown'
import { useLiveSocket } from '../live/useLiveSocket'
import { ErrorPage } from './ErrorPage'

export function LiveHostPage() {
  const { id } = useParams()
  const info = useQuery({ queryKey: ['live', id, 'host'], queryFn: () => api<LiveSessionInfo>(`/live/${id}/host`) })
  if (info.error instanceof ApiError) return <ErrorPage status={info.error.status === 403 ? 403 : 404} />
  if (!info.data) return null
  return <HostGame info={info.data} />
}

function HostGame({ info }: { info: LiveSessionInfo }) {
  const { t, tp } = useI18n()
  const optionText = useOptionText()
  const toast = useToast()
  const [s, dispatch] = useReducer(hostReducer, initialHost)
  const id = info.sessionId
  const topic = (name: string) => `/topic/live/${id}/${name}`

  const { status, send } = useLiveSocket(
    {
      [topic('lobby')]: (lobby: LobbyMessage) => dispatch({ type: 'lobby', lobby }),
      [topic('question')]: (question: QuestionMessage) => dispatch({ type: 'question', question }),
      [topic('progress')]: (progress: ProgressMessage) => dispatch({ type: 'progress', progress }),
      [topic('reveal')]: (reveal: RevealMessage) => dispatch({ type: 'reveal', reveal }),
      [topic('finished')]: (finished: FinishedMessage) => dispatch({ type: 'finished', finished }),
      '/user/queue/live/state': (state: LiveState) => dispatch({ type: 'state', state }),
      '/user/queue/live/error': (e: LiveError) => {
        toast.show(t(e?.code || 'live.error.generic'), true)
        dispatch({ type: 'error' })
      },
    },
    (sendNow) => sendNow(`/app/live/${id}/sync`),
  )

  function command(name: string) {
    if (send(`/app/live/${id}/${name}`)) dispatch({ type: 'busy' })
    else toast.show(t('live.js.notConnected'), true)
  }

  function end() {
    if (window.confirm(t('live.js.endConfirm'))) command('end')
  }

  const { left, total } = useLiveCountdown(s.screen === 'QUESTION' ? s.question : null)
  const q = s.question
  const endButton = (
    <button type="button" className="btn btn-secondary" onClick={end}>
      {t('live.host.end')}
    </button>
  )

  return (
    <main className="container live">
      <div className="live-topbar">
        <div className="row">
          <span className="tag tag-live">{t('common.live')}</span>
          <strong>{info.quizTitle}</strong>
          <span className="muted small">{tp('plural.questions', info.totalQuestions)}</span>
        </div>
        <ConnectionBadge status={status} />
      </div>

      {s.screen === 'LOBBY' && (
        <section className="live-screen">
          <div className="pin-panel">
            <div className="muted">{t('live.host.pin')}</div>
            <div className="pin">{info.pin}</div>
            {/* The hint is our own translation with <strong> markup. */}
            <div className="muted" dangerouslySetInnerHTML={{ __html: t('live.host.pinHint') }} />
          </div>
          <div className="lobby-head">
            <h2>
              <span>{t('live.players')}</span> <span className="count-badge">{s.lobby.count}</span>
            </h2>
            <div className="row">
              {endButton}
              <button type="button" className="btn btn-primary" disabled={s.lobby.count === 0 || s.busy}
                onClick={() => command('start')}>
                {t('live.host.start')}
              </button>
            </div>
          </div>
          <ul className="player-list" aria-live="polite">
            {s.lobby.participants.map((p) => (
              <li key={p.id} className="player-chip enter">
                {p.nickname}
              </li>
            ))}
          </ul>
          {s.lobby.count === 0 && <p className="muted center">{t('live.host.waiting')}</p>}
        </section>
      )}

      {s.screen === 'QUESTION' && q && (
        <section className="live-screen">
          <div className="live-q-head">
            <span className="muted">{counterText(t, q)}</span>
            <span className="tag tag-muted">{t(`enum.questionType.${q.type}`)}</span>
            <span className="spacer" />
            <div className="answered-counter">
              <strong>{s.progress.answered}</strong> / <span>{s.progress.total}</span> <span>{t('live.host.answered')}</span>
            </div>
          </div>
          <div className="live-timer">
            <div className="timer-bar">
              <div className={`timer-fill${left <= 5000 ? ' warning' : ''}`} style={{ width: `${total ? (left / total) * 100 : 0}%` }} />
            </div>
            <div className="timer-big" role="timer">
              {Math.ceil(left / 1000)}
            </div>
          </div>
          {q.imageUrl && <img className="question-image" src={q.imageUrl} alt={t('quiz.take.imageAlt')} />}
          <h1 className="live-question-text">{q.text}</h1>
          <div className={`live-options${q.type === 'TRUE_FALSE' ? ' tf' : ''}`}>
            {q.options.map((o) => (
              <div key={o.id} className="live-option">
                {q.type !== 'TRUE_FALSE' && <span className="letter">{o.letter}</span>}
                <span className="option-text">{optionText(q, o)}</span>
              </div>
            ))}
          </div>
          <div className="live-actions">
            {endButton}
            <button type="button" className="btn btn-primary" disabled={s.busy} onClick={() => command('reveal')}>
              {t('live.host.revealNow')}
            </button>
          </div>
        </section>
      )}

      {s.screen === 'REVEAL' && s.reveal && (
        <section className="live-screen">
          <div className="live-q-head">
            <span className="muted">{counterText(t, s.reveal)}</span>
            <span className="spacer" />
            <div className="answered-counter">
              <strong>{s.reveal.answered}</strong> <span>{t('live.host.answered')}</span>
            </div>
          </div>
          <h2 className="live-question-text small-text">{q?.text}</h2>
          <div className="reveal-grid">
            <div className="card">
              <h3>{t('live.host.answers')}</h3>
              <AnswerBars question={q} reveal={s.reveal} optionText={optionText} />
            </div>
            <div className="card">
              <h3>{t('stats.leaderboard')}</h3>
              <Leaderboard entries={s.reveal.leaderboard} />
            </div>
          </div>
          <div className="live-actions">
            {endButton}
            <button type="button" className="btn btn-primary" disabled={s.busy}
              onClick={() => command(s.reveal?.last ? 'finish' : 'next')}>
              {t(s.reveal.last ? 'live.js.finish' : 'live.js.nextQuestion')}
            </button>
          </div>
        </section>
      )}

      {s.screen === 'FINISHED' && (
        <section className="live-screen">
          <h1 className="center">{t('live.finalResults')}</h1>
          <Podium entries={s.finished?.leaderboard ?? []} />
          <div className="card">
            <h3>{t('live.host.fullRanking')}</h3>
            <Leaderboard entries={s.finished?.leaderboard ?? []} showChange={false} />
            {(s.finished?.leaderboard.length ?? 0) === 0 && <p className="muted">{t('live.host.nobodyPlayed')}</p>}
          </div>
          <div className="live-actions live-actions-center">
            <Link className="btn btn-secondary" to="/dashboard">
              {t('common.backToDashboard')}
            </Link>
            <Link className="btn btn-primary" to={`/statistics?quizId=${info.quizId}`}>
              {t('live.host.viewStats')}
            </Link>
          </div>
        </section>
      )}
      {toast.node}
    </main>
  )
}

function AnswerBars({ question, reveal, optionText }: {
  question: QuestionMessage | null
  reveal: RevealMessage
  optionText: ReturnType<typeof useOptionText>
}) {
  const counts = new Map(reveal.distribution.map((d) => [d.optionId, d.count]))
  const max = Math.max(1, ...reveal.distribution.map((d) => d.count))
  return (
    <div className="live-bars">
      {(question?.options ?? []).map((o) => {
        const correct = reveal.correctOptionIds.includes(o.id)
        const count = counts.get(o.id) ?? 0
        return (
          <div key={o.id} className={`live-bar-row${correct ? ' correct' : ''}`}>
            <div className="live-bar-label">
              <span className="letter">{o.letter}</span>
              <span className="option-text">{optionText(question, o)}</span>
              {correct && <span className="check">✓</span>}
            </div>
            <div className="live-bar-track">
              <div className="live-bar-fill" style={{ width: `${(count / max) * 100}%` }} />
            </div>
            <span className="live-bar-count">{count}</span>
          </div>
        )
      })}
    </div>
  )
}
