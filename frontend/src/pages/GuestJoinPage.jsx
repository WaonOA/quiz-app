import { useState } from 'react'
import { Link, Navigate, useNavigate, useSearchParams } from 'react-router'
import { api } from '../api/client'
import { useAuth } from '../auth/AuthProvider'
import { AvatarPicker } from '../components/Avatar'
import { CodeInput } from '../components/CodeInput'
import { FieldError, GeneralErrors } from '../components/FieldError'
import { NO_ERRORS, toFormErrors } from '../components/formErrors'
import { useI18n } from '../i18n/I18nProvider'
import { LangSwitch } from '../layout/LangSwitch'
import { AVATARS } from '../utils/avatars'

/** `/join?pin=…`: a Live game by PIN. Without an account only a name is needed; students join as themselves. */
export function GuestJoinPage() {
  const { t } = useI18n()
  const { user, ready, joinAsGuest } = useAuth()
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const [pin, setPin] = useState(() => (params.get('pin') ?? '').replace(/\D/g, '').slice(0, 6))
  const [nickname, setNickname] = useState('')
  const [avatar, setAvatar] = useState(() => AVATARS[Math.floor(Math.random() * AVATARS.length)])
  const [errors, setErrors] = useState(NO_ERRORS)
  const [busy, setBusy] = useState(false)

  if (!ready) return null
  if (user?.role === 'TEACHER') return <Navigate to="/dashboard" replace />
  const member = user && !user.guest

  async function submit(e) {
    e?.preventDefault()
    if (busy || pin.length !== 6) return
    setBusy(true)
    try {
      if (!member) await joinAsGuest(pin, nickname, avatar)
      const { sessionId } = await api('/live/join', { method: 'POST', json: { pin } })
      navigate(`/live/${sessionId}/play`)
    } catch (err) {
      setErrors(toFormErrors(err))
      setBusy(false)
    }
  }

  return (
    <div className="auth-shell">
      <header className="auth-top">
        <Link className="logo" to="/login">
          <span>!</span>Quiz
        </Link>
        <LangSwitch />
      </header>
      <main className="auth-main guest-join">
        <form className="auth-card" noValidate onSubmit={submit}>
          <h1 className="auth-title">{t('guest.title')}</h1>
          <p className="muted auth-hint">{t(member ? 'dashboard.live.hint' : 'guest.hint')}</p>
          <GeneralErrors errors={errors} />
          <div className="form-group">
            <span className="label">PIN</span>
            <CodeInput value={pin} onChange={setPin} cellLabel={(i) => t('dashboard.live.digit', i)} onEnter={submit} />
          </div>
          {!member && (
            <div className="form-group">
              <label htmlFor="nickname">{t('guest.nickname')}</label>
              <input
                id="nickname"
                className={`input${errors.fields.nickname ? ' is-invalid' : ''}`}
                maxLength={30}
                autoComplete="nickname"
                value={nickname}
                onChange={(e) => setNickname(e.target.value)}
              />
              <FieldError error={errors.fields.nickname} />
              <AvatarPicker value={avatar} onChange={setAvatar} />
            </div>
          )}
          <button
            type="submit"
            className={`btn btn-primary btn-block${busy ? ' is-loading' : ''}`}
            disabled={busy || pin.length !== 6}
          >
            {t('dashboard.live.submit')}
          </button>
          {!member && (
            <p className="muted small auth-switch">
              <Link to="/login">{t('auth.login')}</Link> · <Link to="/register">{t('auth.register')}</Link>
            </p>
          )}
        </form>
      </main>
    </div>
  )
}
