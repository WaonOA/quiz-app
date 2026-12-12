import { useState } from 'react'
import { Link, useLocation } from 'react-router'
import { api } from '../api/client'
import { FieldError, GeneralErrors } from '../components/FieldError'
import { NO_ERRORS, toFormErrors } from '../components/formErrors'
import { useI18n } from '../i18n/I18nProvider'
import { AuthShell } from '../layout/AuthShell'
import { usePageTitle } from '../hooks/usePageTitle'

/** A form with one field; after a successful request only the message `done` is left. */
function OneFieldPage({ title, hint, done, field, inputProps, submitText, onSubmit }) {
  const { t } = useI18n()
  const [value, setValue] = useState('')
  const [errors, setErrors] = useState(NO_ERRORS)
  const [state, setState] = useState('idle')

  usePageTitle(title)

  async function submit(e) {
    e.preventDefault()
    setState('busy')
    setErrors(NO_ERRORS)
    try {
      await onSubmit(value)
      setState('done')
    } catch (err) {
      setErrors(toFormErrors(err))
      setState('idle')
    }
  }

  return (
    <AuthShell>
      <form className="auth-card" noValidate onSubmit={submit}>
        <h1 className="auth-title">{title}</h1>
        {state === 'done' ? (
          <div className="alert alert-success" role="status">
            {done}
          </div>
        ) : (
          <>
            <p className="muted auth-hint">{hint}</p>
            <GeneralErrors errors={errors} />
            <div className="form-group">
              <label htmlFor={field}>{inputProps.label}</label>
              <input
                id={field}
                className={`input${errors.fields[field] ? ' is-invalid' : ''}`}
                type={inputProps.type}
                autoComplete={inputProps.autoComplete}
                value={value}
                onChange={(e) => setValue(e.target.value)}
              />
              <FieldError error={errors.fields[field]} />
            </div>
            <button type="submit" className="btn btn-primary btn-block" disabled={state === 'busy'}>
              {submitText}
            </button>
          </>
        )}
        <p className="small auth-switch">
          <Link to="/login">{t('auth.login')}</Link>
        </p>
      </form>
    </AuthShell>
  )
}

export function ForgotPasswordPage() {
  const { t } = useI18n()
  return (
    <OneFieldPage
      title={t('reset.request.title')}
      hint={t('reset.request.hint')}
      done={t('reset.request.done')}
      field="email"
      inputProps={{ label: t('auth.email'), type: 'email', autoComplete: 'username' }}
      submitText={t('reset.request.submit')}
      onSubmit={(email) => api('/auth/forgot-password', { method: 'POST', json: { email } })}
    />
  )
}

/** Opened from the letter: the token is after # in the address. */
export function ResetPasswordPage() {
  const { t } = useI18n()
  const token = useLocation().hash.slice(1)
  return (
    <OneFieldPage
      title={t('reset.title')}
      hint={t('reset.hint')}
      done={t('reset.done')}
      field="newPassword"
      inputProps={{ label: t('profile.password.new'), type: 'password', autoComplete: 'new-password' }}
      submitText={t('reset.submit')}
      onSubmit={(newPassword) => api('/auth/reset-password', { method: 'POST', json: { token, newPassword } })}
    />
  )
}
