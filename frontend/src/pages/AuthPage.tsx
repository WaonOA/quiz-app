import { Fragment, useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import type { Role } from '../api/types'
import { useAuth } from '../auth/AuthProvider'
import { FieldError } from '../components/FieldError'
import { NO_ERRORS, toFormErrors, type FormErrors } from '../components/formErrors'
import { useI18n } from '../i18n/I18nProvider'
import { LangSwitch } from '../layout/LangSwitch'

export function AuthPage({ mode }: { mode: 'login' | 'register' }) {
  const { t } = useI18n()
  return (
    <div className="auth-page">
      <section className="auth-intro">
        <Link className="logo" to="/login">
          <span>!</span>Quiz
        </Link>
        <h1>{t('auth.intro.title')}</h1>
        <p>{t('auth.intro.text')}</p>
        <ul className="auth-points">
          {[1, 2, 3, 4].map((i) => (
            <li key={i}>{t(`auth.intro.point${i}`)}</li>
          ))}
        </ul>
      </section>

      <main className="auth-main">
        <div className="auth-lang">
          <LangSwitch />
        </div>
        <div className="card auth-card">
          <div className="segmented" role="tablist">
            <Link to="/login" className={mode === 'login' ? 'active' : undefined} role="tab">
              {t('auth.login')}
            </Link>
            <Link to="/register" className={mode === 'register' ? 'active' : undefined} role="tab">
              {t('auth.register')}
            </Link>
          </div>
          {mode === 'login' ? <LoginForm /> : <RegisterForm />}
        </div>
      </main>
    </div>
  )
}

function useAfterSignIn() {
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: string } | null)?.from
  return () => navigate(from && from !== '/login' ? from : '/dashboard', { replace: true })
}

function LoginForm() {
  const { t } = useI18n()
  const { login } = useAuth()
  const done = useAfterSignIn()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<FormErrors>(NO_ERRORS)
  const [busy, setBusy] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    try {
      await login(email, password)
      done()
    } catch (err) {
      setErrors(toFormErrors(err))
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit} noValidate>
      {errors.general && (
        <div className="alert alert-error" role="alert">
          {t(errors.general.code, ...errors.general.args)}
        </div>
      )}
      <div className="form-group">
        <label htmlFor="login-email">{t('auth.email')}</label>
        <input
          id="login-email"
          className={`input${errors.fields.email ? ' is-invalid' : ''}`}
          type="email"
          autoComplete="username"
          placeholder={t('auth.email.placeholder')}
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          autoFocus
        />
        <FieldError error={errors.fields.email} />
      </div>
      <div className="form-group">
        <label htmlFor="login-password">{t('auth.password')}</label>
        <input
          id="login-password"
          className={`input${errors.fields.password ? ' is-invalid' : ''}`}
          type="password"
          autoComplete="current-password"
          placeholder="••••••••"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
        />
        <FieldError error={errors.fields.password} />
      </div>
      <button type="submit" className={`btn btn-primary btn-block${busy ? ' is-loading' : ''}`} disabled={busy}>
        {t('auth.login.submit')}
      </button>
      <p className="muted small auth-switch">
        <span>{t('auth.login.noAccount')}</span> <Link to="/register">{t('auth.register')}</Link>
      </p>
    </form>
  )
}

function RegisterForm() {
  const { t } = useI18n()
  const { register } = useAuth()
  const done = useAfterSignIn()
  const [form, setForm] = useState({ fullName: '', email: '', password: '', role: 'STUDENT' as Role })
  const [errors, setErrors] = useState<FormErrors>(NO_ERRORS)
  const [busy, setBusy] = useState(false)

  const set = (field: keyof typeof form) => (e: { target: { value: string } }) =>
    setForm((f) => ({ ...f, [field]: e.target.value }))
  const invalid = (field: string) => `input${errors.fields[field] ? ' is-invalid' : ''}`

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    try {
      await register(form)
      done()
    } catch (err) {
      setErrors(toFormErrors(err))
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit} noValidate>
      {errors.general && (
        <div className="alert alert-error" role="alert">
          {t(errors.general.code, ...errors.general.args)}
        </div>
      )}
      <div className="form-group">
        <label htmlFor="fullName">{t('auth.fullName')}</label>
        <input id="fullName" className={invalid('fullName')} autoComplete="name" maxLength={120}
          placeholder={t('auth.fullName.placeholder')} value={form.fullName} onChange={set('fullName')} />
        <FieldError error={errors.fields.fullName} />
      </div>
      <div className="form-group">
        <label htmlFor="email">{t('auth.email')}</label>
        <input id="email" type="email" className={invalid('email')} autoComplete="email" maxLength={160}
          placeholder={t('auth.email.placeholder')} value={form.email} onChange={set('email')} />
        <FieldError error={errors.fields.email} />
      </div>
      <div className="form-group">
        <label htmlFor="password">{t('auth.password')}</label>
        <input id="password" type="password" className={invalid('password')} autoComplete="new-password"
          placeholder={t('auth.password.placeholder')} value={form.password} onChange={set('password')} />
        <FieldError error={errors.fields.password} />
      </div>
      <div className="form-group">
        <span className="label">{t('auth.role')}</span>
        <div className="segmented">
          {(['TEACHER', 'STUDENT'] as Role[]).map((role) => (
            <Fragment key={role}>
              <input type="radio" id={`role-${role}`} name="role" value={role} checked={form.role === role}
                onChange={set('role')} />
              <label htmlFor={`role-${role}`}>{t(`enum.role.${role}`)}</label>
            </Fragment>
          ))}
        </div>
        <FieldError error={errors.fields.role} />
      </div>
      <button type="submit" className={`btn btn-primary btn-block${busy ? ' is-loading' : ''}`} disabled={busy}>
        {t('auth.register.submit')}
      </button>
    </form>
  )
}
