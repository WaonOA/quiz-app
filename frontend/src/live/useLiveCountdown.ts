import { useEffect, useRef, useState } from 'react'
import type { QuestionMessage } from './liveTypes'

/**
 * Milliseconds left of a Live question. Uses the server's start time and the server clock at send time,
 * so a wrong client clock does not matter. `onDone` runs once per question.
 */
export function useLiveCountdown(question: QuestionMessage | null, onDone?: () => void): { left: number; total: number } {
  const total = (question?.timeLimitSeconds ?? 0) * 1000
  const [left, setLeft] = useState(total)
  const done = useRef(onDone)
  done.current = onDone

  useEffect(() => {
    if (!question) return
    const remaining = question.serverStartTime + question.timeLimitSeconds * 1000 - question.serverNow
    const deadline = performance.now() + remaining
    let fired = false
    const tick = () => {
      const ms = Math.max(0, deadline - performance.now())
      setLeft(ms)
      if (ms <= 0 && !fired) {
        fired = true
        clearInterval(handle)
        done.current?.()
      }
    }
    const handle = setInterval(tick, 100)
    tick()
    return () => clearInterval(handle)
  }, [question])

  return { left, total }
}
