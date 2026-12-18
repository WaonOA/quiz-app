import { useQuery } from '@tanstack/react-query'
import { useEffect, useReducer, useRef, useState } from 'react'
import { Link, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { useAuth } from '../auth/AuthProvider'
import { Avatar } from '../components/Avatar'
import { TextAnswer } from '../components/TextAnswer'
import { useI18n } from '../i18n/I18nProvider'
import {
  ConnectionBadge,
  counterText,
  Podium,
  Slide,
  SoundButton,
  useOptionText,
  useTicking,
  useToast,
} from '../live/LiveParts'
import { play } from '../live/sound'

import { initialPlayer, playerReducer } from '../live/playerReducer'
import { useLiveCountdown } from '../live/useLiveCountdown'
import { useLiveSocket } from '../live/useLiveSocket'
import { initialTexts, isTextType, textsLabel, textsReady } from '../utils/answers'
import { ErrorPage } from './ErrorPage'
import { usePageTitle } from '../hooks/usePageTitle'
import { PageStatus } from '../components/QueryStatus'

export function LivePlayerPage() {
  const { id } = useParams()
  const info = useQuery({ queryKey: ['live', id, 'player'], queryFn: () => api(`/live/${id}/player`) })
  if (info.error instanceof ApiError) return <ErrorPage status={info.error.status} code={info.error.body?.code} />
  if (!info.data) return <PageStatus query={info} />
  return <PlayerGame info={info.data} />
}

/**
 * Tells the host each time the player leaves the game page (another tab or app) while a question or its answer is
 * shown. A leave that could not be sent (no connection) goes out on the way back. Returns the count so far.
 */
function useLeftGamePage(inGame, send, id) {
  const [count, setCount] = useState(0)
  const sendRef = useRef(send)
  sendRef.current = send
  const pending = useRef(0)
  useEffect(() => {
    if (!inGame) return
    function onChange() {
      if (document.visibilityState === 'hidden') pending.current += 1
      while (pending.current > 0 && sendRef.current(`/app/live/${id}/left`)) {
        pending.current -= 1
        setCount((n) => n + 1)
      }
    }
    document.addEventListener('visibilitychange', onChange)
    return () => document.removeEventListener('visibilitychange', onChange)
  }, [inGame, id])
  return count
}

function formatSeconds(ms) {
  const s = Math.ceil(ms / 1000)
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`
}

function PlayerGame({ info }) {
  const { t, tp } = useI18n()
  const { user } = useAuth()
  const me = user?.fullName
  const optionText = useOptionText()
  const toast = useToast()
  const [s, dispatch] = useReducer(playerReducer, initialPlayer)
  const stateRef = useRef(s)
  stateRef.current = s
  const id = info.sessionId
  usePageTitle(t('common.live'))
  const topic = (name) => `/topic/live/${id}/${name}`

  const { status, send } = useLiveSocket(
    {
      [topic('lobby')]: (lobby) => dispatch({ type: 'lobby', lobby }),
      [topic('question')]: (question) => dispatch({ type: 'question', question }),
      [topic('reveal')]: (reveal) => dispatch({ type: 'reveal', reveal }),
      [topic('finished')]: (finished) => dispatch({ type: 'finished', finished }),
      '/user/queue/live/question': (question) => dispatch({ type: 'ownQuestion', question }),
      '/user/queue/live/reveal': (reveal) => dispatch({ type: 'reveal', reveal }),
      '/user/queue/live/boosts': (boosts) => dispatch({ type: 'boosts', boosts }),
      '/user/queue/live/state': (state) => dispatch({ type: 'state', state }),
      '/user/queue/live/answer-ack': (ack) => dispatch({ type: 'ack', ack }),
      '/user/queue/live/result': (personal) => dispatch({ type: 'personal', personal }),
      '/user/queue/live/final': (final) => dispatch({ type: 'final', final }),
      '/user/queue/live/error': (e) => {
        const code = e?.code || 'live.error.generic'
        toast.show(t(code), true)
        dispatch({ type: 'error', code })
      },
    },
    // join is idempotent: on every (re)connect it also sends back the current state.
    (sendNow) => sendNow(`/app/live/${id}/join`),
  )

  const { left, total } = useLiveCountdown(
    s.screen === 'QUESTION' && s.question?.type !== 'SLIDE' ? s.question : null,
    () => {
      // At one's own pace nobody else closes the question.
      if (stateRef.current.selfPaced && !stateRef.current.answered) send(`/app/live/${id}/advance`)
      dispatch({ type: 'timeUp' })
    },
  )

  useTicking(left, s.screen === 'QUESTION' && s.question?.type !== 'SLIDE' && !s.answered)
  const inGame = s.screen === 'QUESTION' || s.screen === 'REVEAL'
  const leftCount = useLeftGamePage(inGame, send, id)
  const outcome = s.personal?.graded === false || s.personal?.eligible === false ? null : s.personal
  useEffect(() => {
    if (outcome) play(outcome.correct ? 'correct' : 'wrong')
  }, [outcome])
  const over = s.screen === 'FINISHED' || s.screen === 'DONE'
  useEffect(() => {
    if (over) play('finish')
  }, [over])

  function boost(name) {
    if (!send(`/app/live/${id}/boost`, { boost: name })) toast.show(t('live.js.notConnected'), true)
  }

  function advance() {
    if (!send(`/app/live/${id}/advance`)) toast.show(t('live.js.notConnected'), true)
  }

  function sendAnswer(answer) {
    const current = stateRef.current
    if (!current.question || current.answered || current.timeUp) return
    if (send(`/app/live/${id}/answer`, { questionId: current.question.questionId, ...answer }))
      dispatch({ type: 'sent' })
    else toast.show(t('live.js.notConnected'), true)
  }

  function choose(optionId) {
    const current = stateRef.current
    if (!current.question || current.answered || current.timeUp) return
    dispatch({ type: 'choose', optionId })
    if (current.question.type !== 'MULTIPLE_CHOICE') sendAnswer({ optionIds: [optionId] })
  }

  const q = s.question
  const locked = s.answered || s.timeUp
  const multiple = q?.type === 'MULTIPLE_CHOICE'
  const warning = left <= 5000
  const boosted = s.boosts && s.boosts.questionId === q?.questionId ? s.boosts : null
  const hidden = boosted?.hiddenOptionIds ?? []

  // Final screen: own place from the personal message, or found in the leaderboard by name.
  const mine =
    s.personalFinal ??
    (() => {
      const entry = s.finished?.leaderboard.find((e) => e.nickname === me)
      return entry ? { place: entry.place, score: entry.score, participants: s.finished.leaderboard.length } : null
    })()

  const correctText =
    q && s.reveal
      ? s.reveal.correctTexts?.length
        ? textsLabel(q.type, s.reveal.correctTexts)
        : q.options
            .filter((o) => s.reveal.correctOptionIds.includes(o.id))
            .map((o) => (q.type === 'TRUE_FALSE' ? '' : `${o.letter}. `) + optionText(q, o))
            .join(', ')
      : ''

  const p = s.personal
  const badge = !p
    ? { text: '…', className: 'result-badge', hint: '' }
    : !p.eligible
      ? { text: t('live.js.nextIsYours'), className: 'result-badge', hint: t('live.js.joinedDuring') }
      : p.graded === false && p.answered
        ? { text: t('live.js.answerSaved'), className: 'result-badge correct', hint: t('live.js.notGraded') }
        : p.correct
          ? {
              text: t('live.js.correctPoints', p.points),
              className: 'result-badge correct',
              hint: t('live.js.niceAndFast'),
            }
          : {
              text: t('live.js.incorrect'),
              className: 'result-badge incorrect',
              hint: t(p.answered ? 'live.js.noPoints' : 'live.js.noAnswer'),
            }

  return (
    <main className="container container-narrow live">
      <div className="live-topbar">
        <div className="row">
          <span className="tag tag-live">{t('common.live')}</span>
          <strong>{info.quizTitle}</strong>
        </div>
        <div className="row">
          <SoundButton />
          <ConnectionBadge status={status} />
        </div>
      </div>
      {inGame && (
        <p className={`small take-watch${leftCount ? ' warn' : ' muted'}`}>
          {leftCount ? t('quiz.take.leftNotice', leftCount) : t('live.leaveWarning')}
        </p>
      )}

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
                <Avatar avatar={pl.avatar} name={pl.nickname} /> {pl.nickname}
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

      {s.screen === 'QUESTION' && q?.type === 'SLIDE' && (
        <section className="live-screen">
          <Slide q={q} />
          {s.selfPaced ? (
            <button type="button" className="btn btn-primary btn-block" onClick={advance}>
              {t(q.index === q.total - 1 ? 'live.js.finish' : 'quiz.take.next')}
            </button>
          ) : (
            <p className="muted center">
              <span className="spinner" aria-hidden="true" /> <span>{t('live.player.waitingNext')}</span>
            </p>
          )}
        </section>
      )}

      {s.screen === 'QUESTION' && q && q.type !== 'SLIDE' && (
        <section className="live-screen">
          <div className="live-q-head">
            <span className="muted">{counterText(t, q)}</span>
            <span className="spacer" />
            <div className={`timer${warning ? ' warning' : ''}`} role="timer">
              <span>{formatSeconds(left)}</span>
            </div>
          </div>
          <div className="timer-bar">
            <div
              className={`timer-fill${warning ? ' warning' : ''}`}
              style={{ width: `${total ? (left / total) * 100 : 0}%` }}
            />
          </div>
          {q.imageUrl && <img className="question-image" src={q.imageUrl} alt={t('quiz.take.imageAlt')} />}
          <h2 className="live-question-text">{q.text}</h2>
          {s.boosts && (
            <Boosters q={q} boosts={s.boosts} active={!!boosted?.activeDouble} locked={locked} onUse={boost} />
          )}
          {multiple && <p className="muted select-hint">{t('quiz.take.selectAll')}</p>}
          {isTextType(q.type) && (
            <LiveTextAnswer key={q.questionId} q={q} locked={locked} onSubmit={(texts) => sendAnswer({ texts })} />
          )}
          {!isTextType(q.type) && (
            <div className={`live-choices${q.type === 'TRUE_FALSE' ? ' tf' : ''}${multiple ? ' multi' : ''}`}>
              {q.options.map((o) => {
                const selected = s.selected.includes(o.id)
                return (
                  <button
                    key={o.id}
                    type="button"
                    className={`live-choice${selected ? ' selected' : ''}${hidden.includes(o.id) ? ' removed' : ''}`}
                    aria-pressed={multiple ? selected : undefined}
                    disabled={locked || hidden.includes(o.id)}
                    onClick={() => choose(o.id)}
                  >
                    {q.type !== 'TRUE_FALSE' && <span className="letter">{o.letter}</span>}
                    <span className="option-text">{optionText(q, o)}</span>
                  </button>
                )
              })}
            </div>
          )}
          {multiple && (
            <button
              type="button"
              className="btn btn-primary btn-block"
              disabled={locked || s.selected.length === 0}
              onClick={() => sendAnswer({ optionIds: s.selected })}
            >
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
          {p?.streak > 1 && <p className="streak">🔥 {t('live.player.streak', p.streak)}</p>}
          <div className="stat-grid">
            <div className="stat-block">
              <div className="stat-label">{t('live.player.yourScore')}</div>
              <div className="stat-value primary">{p?.score ?? 0}</div>
            </div>
            <div className="stat-block">
              <div className="stat-label">{t('live.player.place')}</div>
              <div className="stat-value">{p && p.place > 0 ? t('live.js.placeOf', p.place, p.participants) : '–'}</div>
            </div>
            {correctText && (
              <div className="stat-block">
                <div className="stat-label">{t('result.correctAnswer')}</div>
                <div className="stat-value small-value">{correctText}</div>
              </div>
            )}
          </div>
          {s.selfPaced ? (
            <button type="button" className="btn btn-primary btn-block" onClick={advance}>
              {t(s.reveal?.last ? 'live.js.finish' : 'live.js.nextQuestion')}
            </button>
          ) : (
            <p className="muted">
              <span className="spinner" aria-hidden="true" /> <span>{t('live.player.waitingNext')}</span>
            </p>
          )}
        </section>
      )}

      {s.screen === 'DONE' && (
        <section className="live-screen center">
          <div className="pin-panel">
            <h1>{t('live.player.done')}</h1>
            {s.personalFinal && (
              <p className="big-hint">
                {tp('plural.points', s.personalFinal.score)} ·{' '}
                {t('live.js.placeOf', s.personalFinal.place, s.personalFinal.participants)}
              </p>
            )}
            <p className="muted">
              <span className="spinner" aria-hidden="true" /> <span>{t('live.player.waitingOthers')}</span>
            </p>
          </div>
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
          {user?.guest ? (
            <div className="live-actions live-actions-center">
              <Link className="btn btn-secondary" to="/join">
                {t('guest.another')}
              </Link>
              <Link className="btn btn-primary" to="/register">
                {t('auth.register')}
              </Link>
            </div>
          ) : (
            <Link className="btn btn-primary" to="/dashboard">
              {t('common.backToDashboard')}
            </Link>
          )}
        </section>
      )}
      {toast.node}
    </main>
  )
}

/** Each booster works once per game; the server decides whether it fits the question. */
function Boosters({ q, boosts, active, locked, onUse }) {
  const { t } = useI18n()
  const graded = q.type !== 'OPEN' && q.type !== 'POLL'
  const options = (q.type === 'SINGLE_CHOICE' || q.type === 'MULTIPLE_CHOICE') && q.options.length > 2
  return (
    <div className="boosters">
      <button
        type="button"
        className={`btn btn-secondary btn-sm${active ? ' active' : ''}`}
        disabled={locked || boosts.doubleUsed || !graded}
        onClick={() => onUse('DOUBLE')}
      >
        ✨ {t('live.boost.double')}
      </button>
      <button
        type="button"
        className="btn btn-secondary btn-sm"
        disabled={locked || boosts.fiftyUsed || !options}
        onClick={() => onUse('FIFTY')}
      >
        ✂️ {t('live.boost.fifty')}
      </button>
    </div>
  )
}

/** A typed, ordered or matched answer: kept here until the player sends it. */
function LiveTextAnswer({ q, locked, onSubmit }) {
  const { t } = useI18n()
  const [texts, setTexts] = useState(() => initialTexts(q))
  return (
    <form
      onSubmit={(e) => {
        e.preventDefault()
        if (!locked && textsReady(texts)) onSubmit(texts)
      }}
    >
      <p className="muted select-hint">{t(`quiz.take.hint.${q.type}`)}</p>
      <TextAnswer q={q} texts={texts} onChange={setTexts} disabled={locked} />
      <button type="submit" className="btn btn-primary btn-block" disabled={locked || !textsReady(texts)}>
        {t('live.player.submit')}
      </button>
    </form>
  )
}
