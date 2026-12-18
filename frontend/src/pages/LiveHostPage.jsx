import { useQuery } from '@tanstack/react-query'
import { useEffect, useReducer, useState } from 'react'
import { Link, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { Avatar } from '../components/Avatar'
import { QrCode } from '../components/QrCode'
import { useI18n } from '../i18n/I18nProvider'
import { hostReducer, initialHost } from '../live/hostReducer'
import {
  ConnectionBadge,
  counterText,
  Leaderboard,
  Podium,
  Slide,
  SoundButton,
  useOptionText,
  useTicking,
  useToast,
} from '../live/LiveParts'
import { play } from '../live/sound'
import { useLiveCountdown } from '../live/useLiveCountdown'
import { useLiveSocket } from '../live/useLiveSocket'
import { isTextType } from '../utils/answers'
import { isLocalHost } from '../utils/host'
import { ErrorPage } from './ErrorPage'
import { usePageTitle } from '../hooks/usePageTitle'
import { PageStatus } from '../components/QueryStatus'

export function LiveHostPage() {
  const { id } = useParams()
  const info = useQuery({ queryKey: ['live', id, 'host'], queryFn: () => api(`/live/${id}/host`) })
  if (info.error instanceof ApiError) return <ErrorPage status={info.error.status} code={info.error.body?.code} />
  if (!info.data) return <PageStatus query={info} />
  return <HostGame info={info.data} />
}

function HostGame({ info }) {
  const { t, tp } = useI18n()
  const optionText = useOptionText()
  const toast = useToast()
  const [s, dispatch] = useReducer(hostReducer, initialHost)
  const id = info.sessionId
  usePageTitle(t('common.live'))
  const topic = (name) => `/topic/live/${id}/${name}`

  const { status, send } = useLiveSocket(
    {
      [topic('lobby')]: (lobby) => dispatch({ type: 'lobby', lobby }),
      [topic('question')]: (question) => dispatch({ type: 'question', question }),
      [topic('progress')]: (progress) => dispatch({ type: 'progress', progress }),
      [topic('pace')]: (pace) => dispatch({ type: 'pace', pace }),
      [topic('away')]: (away) => dispatch({ type: 'away', away }),
      [topic('reveal')]: (reveal) => dispatch({ type: 'reveal', reveal }),
      [topic('finished')]: (finished) => dispatch({ type: 'finished', finished }),
      '/user/queue/live/state': (state) => dispatch({ type: 'state', state }),
      '/user/queue/live/error': (e) => {
        toast.show(t(e?.code || 'live.error.generic'), true)
        dispatch({ type: 'error' })
      },
    },
    (sendNow) => sendNow(`/app/live/${id}/sync`),
  )

  function command(name, body) {
    if (send(`/app/live/${id}/${name}`, body)) dispatch({ type: 'busy' })
    else toast.show(t('live.js.notConnected'), true)
  }

  function end() {
    if (window.confirm(t('live.js.endConfirm'))) command('end')
  }

  const [selfPaced, setSelfPaced] = useState(false)
  const [bonuses, setBonuses] = useState(true)
  const joinLink = `${window.location.origin}/join?pin=${info.pin}`
  const { left, total } = useLiveCountdown(s.screen === 'QUESTION' && s.question?.type !== 'SLIDE' ? s.question : null)
  const q = s.question
  useTicking(left, s.screen === 'QUESTION' && q?.type !== 'SLIDE')
  const sound = { QUESTION: 'start', REVEAL: 'reveal', FINISHED: 'finish' }[s.screen]
  useEffect(() => {
    if (sound) play(sound)
  }, [sound, q?.questionId])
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
        <div className="row">
          <SoundButton />
          <ConnectionBadge status={status} />
        </div>
      </div>

      {s.screen === 'LOBBY' && (
        <section className="live-screen">
          <div className="pin-panel lobby-join">
            <div>
              <div className="muted">{t('live.host.pin')}</div>
              <div className="pin">{info.pin}</div>
              {/* The hint is our own translation with <strong> markup. */}
              <div className="muted" dangerouslySetInnerHTML={{ __html: t('live.host.pinHint') }} />
              <div className="muted small">
                {t('live.host.link')} <a href={joinLink}>{joinLink}</a>
              </div>
            </div>
            <div className="lobby-qr">
              <QrCode value={joinLink} label={t('live.host.qr')} />
              <div className="muted small">
                {t(isLocalHost(window.location.hostname) ? 'live.host.qrLocal' : 'live.host.qrHint')}
              </div>
            </div>
          </div>
          <div className="lobby-head">
            <h2>
              <span>{t('live.players')}</span> <span className="count-badge">{s.lobby.count}</span>
            </h2>
            <div className="row">
              {endButton}
              <button
                type="button"
                className="btn btn-primary"
                disabled={s.lobby.count === 0 || s.busy}
                onClick={() => command('start', { selfPaced, bonuses })}
              >
                {t('live.host.start')}
              </button>
            </div>
          </div>
          <label className="toggle live-mode">
            <input type="checkbox" checked={selfPaced} onChange={(e) => setSelfPaced(e.target.checked)} />
            <span className="toggle-track" />
            <span>
              {t('live.host.selfPaced')} <span className="muted small">{t('live.host.selfPaced.hint')}</span>
            </span>
          </label>
          <label className="toggle live-mode">
            <input type="checkbox" checked={bonuses} onChange={(e) => setBonuses(e.target.checked)} />
            <span className="toggle-track" />
            <span>
              {t('live.host.bonuses')} <span className="muted small">{t('live.host.bonuses.hint')}</span>
            </span>
          </label>
          <ul className="player-list" aria-live="polite">
            {s.lobby.participants.map((p) => (
              <li key={p.id} className="player-chip enter">
                <Avatar avatar={p.avatar} name={p.nickname} /> {p.nickname}
              </li>
            ))}
          </ul>
          {s.lobby.count === 0 && <p className="muted center">{t('live.host.waiting')}</p>}
        </section>
      )}

      {s.screen === 'QUESTION' && q?.type === 'SLIDE' && (
        <section className="live-screen">
          <Slide q={q} />
          <div className="live-actions">
            {endButton}
            <button
              type="button"
              className="btn btn-primary"
              disabled={s.busy}
              onClick={() => command(q.index === q.total - 1 ? 'finish' : 'next')}
            >
              {t(q.index === q.total - 1 ? 'live.js.finish' : 'quiz.take.next')}
            </button>
          </div>
        </section>
      )}

      {s.screen === 'QUESTION' && q && q.type !== 'SLIDE' && (
        <section className="live-screen">
          <div className="live-q-head">
            <span className="muted">{counterText(t, q)}</span>
            <span className="tag tag-muted">{t(`enum.questionType.${q.type}`)}</span>
            <span className="spacer" />
            <div className="answered-counter">
              <strong>{s.progress.answered}</strong> / <span>{s.progress.total}</span>{' '}
              <span>{t('live.host.answered')}</span>
            </div>
          </div>
          <div className="live-timer">
            <div className="timer-bar">
              <div
                className={`timer-fill${left <= 5000 ? ' warning' : ''}`}
                style={{ width: `${total ? (left / total) * 100 : 0}%` }}
              />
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
          {q.matches?.length > 0 && <p className="live-matches muted">{q.matches.join(' · ')}</p>}
          <div className="live-actions">
            {endButton}
            <button type="button" className="btn btn-primary" disabled={s.busy} onClick={() => command('reveal')}>
              {t('live.host.revealNow')}
            </button>
          </div>
        </section>
      )}

      {s.screen === 'PACE' && s.pace && (
        <section className="live-screen">
          <div className="lobby-head">
            <h2>{t('live.host.pace')}</h2>
            <span className="muted" aria-live="polite">
              {t('live.host.paceDone', s.pace.finished, s.pace.entries.length)}
            </span>
          </div>
          <div className="pin-inline muted">
            {t('live.host.pin')} <strong>{info.pin}</strong>
          </div>
          <ol className="leaderboard pace-list">
            {s.pace.entries.map((p) => (
              <li key={p.participantId} className="board-row">
                <span className={`place${p.place <= 3 ? ' top' : ''}`}>{p.place}</span>
                <Avatar avatar={p.avatar} name={p.nickname} />
                <span className="board-name">{p.nickname}</span>
                <progress max={s.pace.total} value={p.passed} aria-label={p.nickname} />
                <span className="muted small">
                  {p.passed}/{s.pace.total}
                </span>
                <span className="board-score">{p.score}</span>
              </li>
            ))}
          </ol>
          <div className="live-actions live-actions-center">
            <button
              type="button"
              className="btn btn-primary"
              disabled={s.busy}
              onClick={() => (s.pace.finished === s.pace.entries.length ? command('end') : end())}
            >
              {t('live.host.end')}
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
              {isTextType(q?.type) ? (
                <TextReveal question={q} reveal={s.reveal} />
              ) : (
                <AnswerBars question={q} reveal={s.reveal} optionText={optionText} />
              )}
            </div>
            <div className="card">
              <h3>{t('stats.leaderboard')}</h3>
              <Leaderboard entries={s.reveal.leaderboard} />
            </div>
          </div>
          <div className="live-actions">
            {endButton}
            <button
              type="button"
              className="btn btn-primary"
              disabled={s.busy}
              onClick={() => command(s.reveal?.last ? 'finish' : 'next')}
            >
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
      {s.away.length > 0 && (
        <section className="card live-away" aria-labelledby="live-away-title">
          <h2 id="live-away-title">{t('live.away.title')}</h2>
          <ul>
            {s.away.map((e) => (
              <li key={e.participantId}>
                <span>{e.nickname}</span>
                <span className="tag tag-hard">⚠ {e.count}</span>
              </li>
            ))}
          </ul>
        </section>
      )}
      {toast.node}
    </main>
  )
}

function AnswerBars({ question, reveal, optionText }) {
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

/** The solution of a typed, ordered or matched question; for an open one what the players wrote. */
function TextReveal({ question, reveal }) {
  const { t } = useI18n()
  const open = question.type === 'OPEN'
  const lines = open ? reveal.openAnswers : reveal.correctTexts
  const List = question.type === 'ORDERING' ? 'ol' : 'ul'
  return (
    <>
      {!open && <p className="muted">{t('result.ofAnswersCorrect', reveal.correctCount, reveal.answered)}</p>}
      {lines.length === 0 ? (
        <p className="muted">{t('stats.hardest.empty')}</p>
      ) : (
        <List className={`text-reveal${open ? ' open' : ''}`}>
          {lines.map((line, i) => (
            <li key={i}>{line}</li>
          ))}
        </List>
      )}
    </>
  )
}
