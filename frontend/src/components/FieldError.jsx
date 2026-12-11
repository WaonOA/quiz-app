import { useI18n } from '../i18n/I18nProvider'

/** The translated error under a form field, or nothing. */
export function FieldError({ error }) {
  const { t } = useI18n()
  if (!error) return null
  return <div className="field-error">{t(error.code, ...(error.args ?? []))}</div>
}

/** The alert at the top of a form, or nothing. */
export function GeneralErrors({ errors }) {
  const { t } = useI18n()
  if (errors.general.length === 0) return null
  return (
    <div className="alert alert-error" role="alert">
      {errors.general.length === 1 ? (
        t(errors.general[0].code, ...errors.general[0].args)
      ) : (
        <ul>
          {errors.general.map((e, i) => (
            <li key={i}>{t(e.code, ...e.args)}</li>
          ))}
        </ul>
      )}
    </div>
  )
}
