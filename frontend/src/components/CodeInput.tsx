import { useRef, type ClipboardEvent, type KeyboardEvent } from 'react'

interface Props {
  value: string
  onChange: (code: string) => void
  /** Accessible label of cell i (1-based). */
  cellLabel: (i: number) => string
  length?: number
  onEnter?: () => void
}

/** Code in separate cells (quiz join code, live PIN): digits only, auto-advance, backspace, paste. */
export function CodeInput({ value, onChange, cellLabel, length = 6, onEnter }: Props) {
  const refs = useRef<(HTMLInputElement | null)[]>([])
  const digits = Array.from({ length }, (_, i) => value[i] ?? '')

  const focus = (i: number) => refs.current[Math.max(0, Math.min(i, length - 1))]?.focus()

  function fill(start: number, text: string) {
    const next = [...digits]
    text.split('').forEach((d, k) => {
      if (start + k < length) next[start + k] = d
    })
    onChange(next.join('').slice(0, length))
    focus(start + text.length)
  }

  function onInput(i: number, raw: string) {
    const only = raw.replace(/[^0-9]/g, '')
    if (!only) {
      const next = [...digits]
      next[i] = ''
      onChange(next.join(''))
      return
    }
    // Typing over a filled cell gives two characters; keep the newly typed one.
    const text = only.length === 2 && digits[i] && only.startsWith(digits[i]) ? only.slice(1) : only
    fill(i, text.slice(0, length - i))
  }

  function onKeyDown(i: number, e: KeyboardEvent<HTMLInputElement>) {
    if (e.key === 'Backspace' && !digits[i] && i > 0) {
      e.preventDefault()
      const next = [...digits]
      next[i - 1] = ''
      onChange(next.join(''))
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

  function onPaste(i: number, e: ClipboardEvent<HTMLInputElement>) {
    e.preventDefault()
    const text = e.clipboardData.getData('text').replace(/[^0-9]/g, '').slice(0, length)
    if (!text) return
    const start = text.length === length ? 0 : i
    fill(start, text.slice(0, length - start))
  }

  return (
    <div className="code-cells">
      {digits.map((d, i) => (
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
