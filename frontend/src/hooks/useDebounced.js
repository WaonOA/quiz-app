import { useEffect, useState } from 'react'

/** `value`, once it has stopped changing for `delay` ms (so typing does not send a request per key). */
export function useDebounced(value, delay) {
  const [settled, setSettled] = useState(value)
  useEffect(() => {
    const timer = setTimeout(() => setSettled(value), delay)
    return () => clearTimeout(timer)
  }, [value, delay])
  return settled
}
