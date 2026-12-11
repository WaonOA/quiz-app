import { useEffect, useRef, useState } from 'react'

/** Code in separate cells (quiz join code, live PIN): digits only, auto-advance, backspace, paste. */
export function CodeInput({ value, onChange, cellLabel, length = 6, onEnter }) {
  const refs = useRef([])
  const toCells = (code) => Array.from({ length }, (_, i) => code[i] ?? '')
  // The cells keep their gaps (a cleared middle cell stays empty): a new value from the parent replaces them
  // only when it is not the code we just sent (e.g. a reset to '').
  const [cells, setCells] = useState(() => toCells(value))
  const [sent, setSent] = useState(value)
  const [prev, setPrev] = useState(value)
  if (value !== prev) {
    setPrev(value)
    if (value !== sent) setCells(toCells(value))
  }
  // Read by the handlers between a keystroke and the next render: fast typing must not lose digits.
  const latest = useRef(cells)
  useEffect(() => {
    latest.current = cells
  }, [cells])

  function emit(next) {
    const code = next.join('').slice(0, length)
    latest.current = next
    setCells(next)
    setSent(code)
    onChange(code)
  }

  const focus = (i) => refs.current[Math.max(0, Math.min(i, length - 1))]?.focus()

  function fill(start, text) {
    const next = [...latest.current]
    text.split('').forEach((d, k) => {
      if (start + k < length) next[start + k] = d
    })
    emit(next)
    focus(start + text.length)
  }

  function onInput(i, raw) {
    const only = raw.replace(/[^0-9]/g, '')
    const current = latest.current
    if (!only) {
      const next = [...current]
      next[i] = ''
      emit(next)
      return
    }
    // Typing over a filled cell gives two characters; keep the newly typed one.
    const text = only.length === 2 && current[i] && only.startsWith(current[i]) ? only.slice(1) : only
    fill(i, text.slice(0, length - i))
  }

  function onKeyDown(i, e) {
    const current = latest.current
    if (e.key === 'Backspace' && !current[i] && i > 0) {
      e.preventDefault()
      const next = [...current]
      next[i - 1] = ''
      emit(next)
      focus(i - 1)
    } else if (e.key === 'ArrowLeft' && i > 0) {
      focus(i - 1)
    } else if (e.key === 'ArrowRight') {
      focus(i + 1)
    } else if (e.key === 'Enter') {
      e.preventDefault()
      onEnter?.()
    }
  }

  function onPaste(i, e) {
    e.preventDefault()
    const text = e.clipboardData
      .getData('text')
      .replace(/[^0-9]/g, '')
      .slice(0, length)
    if (!text) return
    const start = text.length === length ? 0 : i
    fill(start, text.slice(0, length - start))
  }

  return (
    <div className="code-cells">
      {cells.map((d, i) => (
        <input
          key={i}
          ref={(el) => {
            refs.current[i] = el
          }}
          className="code-cell"
          type="text"
          inputMode="numeric"
          maxLength={2}
          autoComplete="off"
          aria-label={cellLabel(i + 1)}
          value={d}
          onChange={(e) => onInput(i, e.target.value)}
          onKeyDown={(e) => onKeyDown(i, e)}
          onPaste={(e) => onPaste(i, e)}
          onFocus={(e) => e.target.select()}
        />
      ))}
    </div>
  )
}
