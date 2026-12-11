import { useEffect, useState } from 'react'
import { useI18n } from '../i18n/I18nProvider'
import type { LeaderboardEntry, LiveOption, QuestionMessage } from './liveTypes'
import type { ConnectionStatus } from './useLiveSocket'

const CONNECTION_KEYS: Record<ConnectionStatus, string> = {
  connecting: 'live.js.connecting',
  connected: 'live.js.connected',
  reconnecting: 'live.js.reconnecting',
}

export function ConnectionBadge({ status }: { status: ConnectionStatus }) {
  const { t } = useI18n()
  return (
    <div className="conn" data-state={status} role="status" aria-live="polite">
      <span className="conn-dot" aria-hidden="true" />
      <span className="conn-text">{t(CONNECTION_KEYS[status])}</span>
    </div>
  )
}

/** Text of an option: True/False answers are system texts, shown in the viewer's language. */
export function useOptionText() {
  const { t } = useI18n()
  return (question: QuestionMessage | null, option: LiveOption) =>
    question?.type === 'TRUE_FALSE' ? t(option.letter === 'A' ? 'common.answer.true' : 'common.answer.false') : option.text
}

export function Leaderboard({ entries, highlight, showChange = true }: {
  entries: LeaderboardEntry[]
  highlight?: string
  showChange?: boolean
}) {
  return (
    <ol className="leaderboard">
      {entries.map((e) => (
        <li key={e.participantId} className={`board-row${highlight && e.nickname === highlight ? ' me' : ''}`}>
          <span className={`place${e.place <= 3 ? ' top' : ''}`}>{e.place}</span>
          <span className="board-name">{e.nickname}</span>
          {showChange && e.change > 0 && <span className="board-change up">▲{e.change}</span>}
          {showChange && e.change < 0 && <span className="board-change down">▼{-e.change}</span>}
          <span className="board-score">{e.score}</span>
        </li>
      ))}
    </ol>
  )
}

export function Podium({ entries }: { entries: LeaderboardEntry[] }) {
  const { tp } = useI18n()
  return (
    <div className="podium">
      {[1, 0, 2].map((i) => {
        const e = entries[i]
        if (!e) return null
        return (
          <div key={i} className={`podium-col podium-${i + 1}`}>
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
  const [toast, setToast] = useState<{ text: string; error: boolean; id: number } | null>(null)
  useEffect(() => {
    if (!toast) return
    const handle = setTimeout(() => setToast(null), 4000)
    return () => clearTimeout(handle)
  }, [toast])
  const show = (text: string, error = false) => setToast({ text, error, id: Date.now() })
  const node = (
    <div className={`toast${toast ? '' : ' hidden'}${toast?.error ? ' toast-error' : ''}`} role="status" aria-live="polite">
      {toast?.text}
    </div>
  )
  return { show, node }
}

export function counterText(t: (key: string, ...args: unknown[]) => string, q: { index: number; total: number }) {
  return t('quiz.take.questionOf', q.index + 1, q.total)
}
