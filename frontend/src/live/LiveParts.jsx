import { useEffect, useState } from 'react'
import { Avatar } from '../components/Avatar'
import { useI18n } from '../i18n/I18nProvider'
import { isSoundOn, play, setSoundOn } from './sound'
const CONNECTION_KEYS = {
  connecting: 'live.js.connecting',
  connected: 'live.js.connected',
  reconnecting: 'live.js.reconnecting',
}

export function ConnectionBadge({ status }) {
  const { t } = useI18n()
  return (
    <div className="conn" data-state={status} role="status" aria-live="polite">
      <span className="conn-dot" aria-hidden="true" />
      <span className="conn-text">{t(CONNECTION_KEYS[status])}</span>
    </div>
  )
}

/** A lesson slide between the questions. */
export function Slide({ q }) {
  const { t } = useI18n()
  return (
    <>
      <div className="muted">{counterText(t, q)}</div>
      <h1 className="live-question-text">{q.text}</h1>
      {q.imageUrl && <img className="question-image" src={q.imageUrl} alt={t('quiz.take.imageAlt')} />}
      {q.body && <p className="slide-body">{q.body}</p>}
    </>
  )
}

export function SoundButton() {
  const { t } = useI18n()
  const [on, setOn] = useState(isSoundOn)
  return (
    <button
      type="button"
      className="btn btn-secondary btn-sm"
      aria-pressed={on}
      aria-label={t('live.sound')}
      title={t('live.sound')}
      onClick={() => {
        setSoundOn(!on)
        setOn(!on)
      }}
    >
      {on ? '🔊' : '🔇'}
    </button>
  )
}

/** Ticks during the last five seconds. */
export function useTicking(left, active) {
  const second = active ? Math.ceil(left / 1000) : 0
  useEffect(() => {
    if (second > 0 && second <= 5) play('tick')
  }, [second])
}

/** Text of an option: True/False answers are system texts, shown in the viewer's language. */
export function useOptionText() {
  const { t } = useI18n()
  return (question, option) =>
    question?.type === 'TRUE_FALSE'
      ? t(option.letter === 'A' ? 'common.answer.true' : 'common.answer.false')
      : option.text
}

export function Leaderboard({ entries, highlight, showChange = true }) {
  return (
    <ol className="leaderboard">
      {entries.map((e) => (
        <li key={e.participantId} className={`board-row${highlight && e.nickname === highlight ? ' me' : ''}`}>
          <span className={`place${e.place <= 3 ? ' top' : ''}`}>{e.place}</span>
          <Avatar avatar={e.avatar} name={e.nickname} />
          <span className="board-name">{e.nickname}</span>
          {showChange && e.change > 0 && <span className="board-change up">▲{e.change}</span>}
          {showChange && e.change < 0 && <span className="board-change down">▼{-e.change}</span>}
          <span className="board-score">{e.score}</span>
        </li>
      ))}
    </ol>
  )
}

export function Podium({ entries }) {
  const { tp } = useI18n()
  return (
    <div className="podium">
      {[1, 0, 2].map((i) => {
        const e = entries[i]
        if (!e) return null
        return (
          <div key={i} className={`podium-col podium-${i + 1}`}>
            <Avatar avatar={e.avatar} name={e.nickname} className="big" />
            <div className="podium-name">{e.nickname}</div>
            <div className="podium-score">{tp('plural.points', e.score)}</div>
            <div className="podium-block">{i + 1}</div>
          </div>
        )
      })}
    </div>
  )
}

/** Short message at the bottom of the screen; a new message restarts its 4 seconds. */
export function useToast() {
  const [toast, setToast] = useState(null)
  useEffect(() => {
    if (!toast) return
    const handle = setTimeout(() => setToast(null), 4000)
    return () => clearTimeout(handle)
  }, [toast])
  const show = (text, error = false) => setToast({ text, error, id: Date.now() })
  const node = (
    <div
      className={`toast${toast ? '' : ' hidden'}${toast?.error ? ' toast-error' : ''}`}
      role="status"
      aria-live="polite"
    >
      {toast?.text}
    </div>
  )
  return { show, node }
}

export function counterText(t, q) {
  return t('quiz.take.questionOf', q.index + 1, q.total)
}
