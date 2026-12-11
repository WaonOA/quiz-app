import { ApiError } from '../api/client'

export const NO_ERRORS = { general: [], fields: {} }

export function toFormErrors(error) {
  if (!(error instanceof ApiError)) return { general: [{ code: 'error.generic.text', args: [] }], fields: {} }
  const fields = {}
  const general = []
  for (const f of error.body.fieldErrors) {
    if (f.field) fields[f.field] ??= f
    else general.push(f)
  }
  if (general.length === 0) general.push({ code: error.body.code, args: error.body.args })
  return { general, fields }
}
