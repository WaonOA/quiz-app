import { useEffect } from 'react'

/** After a refused save, scrolls to the first wrong field: in a long form it may be far from the button. */
export function useShowFirstError(errors, form) {
  useEffect(() => {
    if (!Object.keys(errors.fields).length) return
    // The result of reading a Word file is not an error of the form.
    const first = [...document.querySelectorAll(`${form} .is-invalid, ${form} .field-error`)].find(
      (e) => !e.closest('.word-questions, .builder-actions'),
    )
    first?.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
    if (first?.matches('input, select, textarea')) first.focus({ preventScroll: true })
  }, [errors, form])
}
