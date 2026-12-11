import { ApiError } from '../api/client'
import type { ApiFieldError } from '../api/types'

type Message = Pick<ApiFieldError, 'code' | 'args'>

export interface FormErrors {
  /** Messages for the top of the form: errors not tied to a field, or "fix the fields" when some are. */
  general: Message[]
  /** First error per field path, e.g. "email" or "questions[2].options[1].text". */
  fields: Record<string, ApiFieldError>
}

export const NO_ERRORS: FormErrors = { general: [], fields: {} }

export function toFormErrors(error: unknown): FormErrors {
  if (!(error instanceof ApiError)) return { general: [{ code: 'error.generic.text', args: [] }], fields: {} }
  const fields: Record<string, ApiFieldError> = {}
  const general: Message[] = []
  for (const f of error.body.fieldErrors) {
    if (f.field) fields[f.field] ??= f
    else general.push(f)
  }
  if (general.length === 0) general.push({ code: error.body.code, args: error.body.args })
  return { general, fields }
}
