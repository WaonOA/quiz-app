import { useEffect, useRef, useState } from 'react'

/**
 * Seconds left of a countdown that restarts whenever `key` changes (e.g. the question id).
 * Counts from a deadline, so a slow tab does not stretch the time. `onDone` runs once per key.
 */
export function useCountdown(seconds: number, onDone: () => void, key: unknown): number {
  const [left, setLeft] = useState(Math.max(0, Math.ceil(seconds)))
  const done = useRef(onDone)
  done.current = onDone

  useEffect(() => {
    const deadline = Date.now() + seconds * 1000
    let fired = false
    const tick = () => {
      const remaining = Math.max(0, Math.ceil((deadline - Date.now()) / 1000))
      setLeft(remaining)
      if (remaining <= 0 && !fired) {
        fired = true
        clearInterval(handle)
        done.current()
      }
    }
    const handle = setInterval(tick, 250)
    tick()
    return () => clearInterval(handle)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key])

  return left
}
