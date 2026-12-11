import type { ApiFieldError } from '../api/types'
import { useI18n } from '../i18n/I18nProvider'

/** The translated error under a form field, or nothing. */
export function FieldError({ error }: { error?: Pick<ApiFieldError, 'code' | 'args'> }) {
  const { t } = useI18n()
  if (!error) return null
  return <div className="field-error">{t(error.code, ...(error.args ?? []))}</div>
}
