import { ApiError } from '../api/client'
import type { ApiFieldError } from '../api/types'

export interface FormErrors {
  /** Error not tied to a field (shown at the top of the form). */
  general?: Pick<ApiFieldError, 'code' | 'args'>
  /** First error per field path, e.g. "email" or "questions[2].options[1].text". */
  fields: Record<string, ApiFieldError>
}

export const NO_ERRORS: FormErrors = { fields: {} }

export function toFormErrors(error: unknown): FormErrors {
  if (!(error instanceof ApiError)) return { general: { code: 'error.generic.text', args: [] }, fields: {} }
  const fields: Record<string, ApiFieldError> = {}
  for (const f of error.body.fieldErrors) fields[f.field] ??= f
  const general = error.body.fieldErrors.length === 0 ? { code: error.body.code, args: error.body.args } : undefined
  return { general, fields }
}
