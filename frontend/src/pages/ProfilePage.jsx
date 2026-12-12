import { useState } from 'react'
import { useAuth } from '../auth/AuthProvider'
import { Avatar, AvatarPicker } from '../components/Avatar'
import { FieldError, GeneralErrors } from '../components/FieldError'
import { NO_ERRORS, toFormErrors } from '../components/formErrors'
import { useI18n } from '../i18n/I18nProvider'
import { usePageTitle } from '../hooks/usePageTitle'

/** The signed-in user's account: name and password. */
export function ProfilePage() {
  const { t } = useI18n()
  const { user } = useAuth()
  usePageTitle(t('profile.title'))
  return (
    <main className="container profile-page">
      <div className="page-header">
        <div>
          <h1>{t('profile.title')}</h1>
        </div>
      </div>
      <section className="panel profile-summary">
        <Avatar avatar={user.avatar} name={user.fullName} className="nav-avatar profile-avatar" />
        <div>
          <div className="profile-name">{user.fullName}</div>
          <div className="muted">
            {user.email} · {t(`enum.role.${user.role}`)}
          </div>
        </div>
      </section>
      <AvatarForm />
      <div className="profile-grid">
        <NameForm />
        <PasswordForm />
      </div>
    </main>
  )
}

/** Saved at once: there is nothing to check or undo. */
function AvatarForm() {
  const { t } = useI18n()
  const { user, changeAvatar } = useAuth()
  const [errors, setErrors] = useState(NO_ERRORS)
  return (
    <section className="panel profile-avatars">
      <h2>{t('avatar.title')}</h2>
      <GeneralErrors errors={errors} />
      <AvatarPicker
        value={user.avatar}
        onChange={(avatar) =>
          changeAvatar(avatar).then(
            () => setErrors(NO_ERRORS),
            (err) => setErrors(toFormErrors(err)),
          )
        }
      />
    </section>
  )
}

function NameForm() {
  const { t } = useI18n()
  const { user, changeName } = useAuth()
  const [fullName, setFullName] = useState(user.fullName)
  const [errors, setErrors] = useState(NO_ERRORS)
  const [saved, setSaved] = useState(false)
  const [busy, setBusy] = useState(false)

  async function submit(e) {
    e.preventDefault()
    setBusy(true)
    setSaved(false)
    setErrors(NO_ERRORS)
    try {
      await changeName(fullName)
      setSaved(true)
    } catch (err) {
      setErrors(toFormErrors(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="panel" onSubmit={submit} noValidate>
      <h2>{t('profile.name.title')}</h2>
      {saved && (
        <div className="alert alert-success" role="status">
          {t('profile.name.saved')}
        </div>
      )}
      <GeneralErrors errors={errors} />
      <div className="form-group">
        <label htmlFor="profile-name">{t('auth.fullName')}</label>
        <input
          id="profile-name"
          className={errors.fields.fullName ? 'input is-invalid' : 'input'}
          autoComplete="name"
          maxLength={120}
          value={fullName}
          onChange={(e) => setFullName(e.target.value)}
        />
        <FieldError error={errors.fields.fullName} />
      </div>
      <button type="submit" className="btn btn-primary" disabled={busy}>
        {t('profile.name.save')}
      </button>
    </form>
  )
}

function PasswordForm() {
  const { t } = useI18n()
  const { changePassword } = useAuth()
  const [form, setForm] = useState({ currentPassword: '', newPassword: '' })
  const [errors, setErrors] = useState(NO_ERRORS)
  const [saved, setSaved] = useState(false)
  const [busy, setBusy] = useState(false)
  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }))
  const invalid = (key) => (errors.fields[key] ? 'input is-invalid' : 'input')

  async function submit(e) {
    e.preventDefault()
    setBusy(true)
    setSaved(false)
    setErrors(NO_ERRORS)
    try {
      await changePassword(form.currentPassword, form.newPassword)
      setForm({ currentPassword: '', newPassword: '' })
      setSaved(true)
    } catch (err) {
      setErrors(toFormErrors(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="panel" onSubmit={submit} noValidate>
      <h2>{t('profile.password.title')}</h2>
      {saved && (
        <div className="alert alert-success" role="status">
          {t('profile.password.changed')}
        </div>
      )}
      <GeneralErrors errors={errors} />
      <div className="form-group">
        <label htmlFor="currentPassword">{t('profile.password.current')}</label>
        <input
          id="currentPassword"
          type="password"
          className={invalid('currentPassword')}
          autoComplete="current-password"
          value={form.currentPassword}
          onChange={set('currentPassword')}
        />
        <FieldError error={errors.fields.currentPassword} />
      </div>
      <div className="form-group">
        <label htmlFor="newPassword">{t('profile.password.new')}</label>
        <input
          id="newPassword"
          type="password"
          className={invalid('newPassword')}
          autoComplete="new-password"
          maxLength={100}
          placeholder={t('auth.password.placeholder')}
          value={form.newPassword}
          onChange={set('newPassword')}
        />
        <FieldError error={errors.fields.newPassword} />
      </div>
      <button type="submit" className="btn btn-primary" disabled={busy}>
        {t('profile.password.change')}
      </button>
    </form>
  )
}
