import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { useAuth } from '../auth/AuthProvider'
import { FieldError, GeneralErrors } from '../components/FieldError'
import { NO_ERRORS, toFormErrors } from '../components/formErrors'
import { useI18n } from '../i18n/I18nProvider'
import { TopControls } from '../layout/TopControls'
import { usePageTitle } from '../hooks/usePageTitle'

export function AuthPage({ mode }) {
  const { t } = useI18n()
  usePageTitle(t(mode === 'login' ? 'nav.login' : 'auth.register.title'))
  return (
    <div className="auth-shell">
      <header className="auth-top">
        <Link className="logo" to="/login">
          <span>!</span>Quiz
        </Link>
        <TopControls />
      </header>
      <div className="auth-page">
        <section className="auth-intro">
          <h1>{t('auth.intro.title')}</h1>
          <p>{t('auth.intro.text')}</p>
          <ol className="auth-points">
            {[1, 2, 3, 4].map((i) => (
              <li key={i}>
                <span className="auth-point-num">{String(i).padStart(2, '0')}</span>
                <span>{t(`auth.intro.point${i}`)}</span>
              </li>
            ))}
          </ol>
          <p className="auth-foot">{t('auth.intro.footer')}</p>
        </section>

        <main className="auth-main">
          <div className="auth-card">
            <nav className="auth-tabs" role="tablist">
              <Link to="/login" className={mode === 'login' ? 'active' : undefined} role="tab">
                {t('auth.login')}
              </Link>
              <Link to="/register" className={mode === 'register' ? 'active' : undefined} role="tab">
                {t('auth.register')}
              </Link>
            </nav>
            <h2 className="auth-title">{t(mode === 'login' ? 'auth.login.title' : 'auth.register.title')}</h2>
            <p className="muted auth-hint">{t('auth.emailHint')}</p>
            {mode === 'login' ? <LoginForm /> : <RegisterForm />}
            <p className="small auth-switch">
              <Link to="/join">{t('guest.link')}</Link>
            </p>
          </div>
        </main>
      </div>
    </div>
  )
}

function useAfterSignIn() {
  const navigate = useNavigate()
  const location = useLocation()
  const from = location.state?.from
  return () => navigate(from && from !== '/login' ? from : '/dashboard', { replace: true })
}

function LoginForm() {
  const { t } = useI18n()
  const { login } = useAuth()
  const done = useAfterSignIn()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState(NO_ERRORS)
  const [busy, setBusy] = useState(false)

  async function submit(e) {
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
      <GeneralErrors errors={errors} />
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
      <p className="small auth-switch">
        <Link to="/forgot">{t('reset.link')}</Link>
      </p>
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
  const [form, setForm] = useState({ fullName: '', email: '', password: '', role: 'STUDENT' })
  const [errors, setErrors] = useState(NO_ERRORS)
  const [busy, setBusy] = useState(false)

  const set = (field) => (e) => setForm((f) => ({ ...f, [field]: e.target.value }))
  const invalid = (field) => `input${errors.fields[field] ? ' is-invalid' : ''}`

  async function submit(e) {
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
      <GeneralErrors errors={errors} />
      <div className="form-group">
        <label htmlFor="fullName">{t('auth.fullName')}</label>
        <input
          id="fullName"
          className={invalid('fullName')}
          autoComplete="name"
          maxLength={120}
          placeholder={t('auth.fullName.placeholder')}
          value={form.fullName}
          onChange={set('fullName')}
        />
        <FieldError error={errors.fields.fullName} />
      </div>
      <div className="form-group">
        <label htmlFor="email">{t('auth.email')}</label>
        <input
          id="email"
          type="email"
          className={invalid('email')}
          autoComplete="email"
          maxLength={160}
          placeholder={t('auth.email.placeholder')}
          value={form.email}
          onChange={set('email')}
        />
        <FieldError error={errors.fields.email} />
      </div>
      <div className="form-group">
        <label htmlFor="password">{t('auth.password')}</label>
        <input
          id="password"
          type="password"
          className={invalid('password')}
          autoComplete="new-password"
          placeholder={t('auth.password.placeholder')}
          value={form.password}
          onChange={set('password')}
        />
        <FieldError error={errors.fields.password} />
      </div>
      <div className="form-group">
        <span className="label">{t('auth.role')}</span>
        <div className="role-cards">
          {['TEACHER', 'STUDENT'].map((role) => (
            <label key={role} className={`role-card${form.role === role ? ' active' : ''}`} htmlFor={`role-${role}`}>
              <input
                type="radio"
                id={`role-${role}`}
                name="role"
                value={role}
                checked={form.role === role}
                onChange={set('role')}
                aria-labelledby={`role-${role}-title`}
                aria-describedby={`role-${role}-hint`}
              />
              <span>
                <span className="role-card-title" id={`role-${role}-title`}>
                  {t(`enum.role.${role}`)}
                </span>
                <span className="role-card-hint" id={`role-${role}-hint`}>
                  {t(`auth.role.hint.${role}`)}
                </span>
              </span>
            </label>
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
