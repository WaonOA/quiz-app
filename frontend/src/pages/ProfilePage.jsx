import { useState } from 'react'
import { useAuth } from '../auth/AuthProvider'
import { Link } from 'react-router'
import { AvatarPicker } from '../components/Avatar'
import { ProfileHero } from '../components/ProfileHero'
import { COVERS, coverClass } from '../utils/covers'
import { FieldError, GeneralErrors } from '../components/FieldError'
import { NO_ERRORS, toFormErrors } from '../components/formErrors'
import { useI18n } from '../i18n/I18nProvider'
import { usePageTitle } from '../hooks/usePageTitle'

/** The signed-in user's account: the look of the profile, name and password. */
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
      <ProfileHero person={user} details={user.email}>
        <Link className="btn btn-secondary btn-sm" to={`/users/${user.id}`}>
          {t('profile.preview')}
        </Link>
      </ProfileHero>
      <AvatarForm />
      <LookForm />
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
  const { user, changeAvatar, changeAvatarImage, removeAvatarImage } = useAuth()
  const [errors, setErrors] = useState(NO_ERRORS)
  const [busy, setBusy] = useState(false)
  const run = (action) => {
    setBusy(true)
    action()
      .then(
        () => setErrors(NO_ERRORS),
        (err) => setErrors(toFormErrors(err)),
      )
      .finally(() => setBusy(false))
  }
  return (
    <section className="panel profile-avatars">
      <h2>{t('avatar.title')}</h2>
      <GeneralErrors errors={errors} />
      <div className="avatar-upload">
        <label className="btn btn-secondary btn-sm">
          {t('avatar.upload')}
          <input
            type="file"
            className="visually-hidden"
            accept="image/png,image/jpeg,image/webp,image/gif"
            disabled={busy}
            onChange={(e) => {
              const file = e.target.files[0]
              e.target.value = ''
              if (file) run(() => changeAvatarImage(file))
            }}
          />
        </label>
        {user.avatarImage && (
          <button type="button" className="btn btn-ghost btn-sm" disabled={busy} onClick={() => run(removeAvatarImage)}>
            {t('avatar.remove')}
          </button>
        )}
        <span className="muted small">{t('avatar.upload.hint')}</span>
      </div>
      {/* With a picture uploaded, neither the initials nor a ready-made avatar is the chosen one. */}
      <AvatarPicker
        value={user.avatarImage ? 'picture' : user.avatar}
        onChange={(avatar) => run(() => changeAvatar(avatar))}
      />
    </section>
  )
}

/** Status, about and cover: saved together with one button. */
function LookForm() {
  const { t } = useI18n()
  const { user, updateProfile } = useAuth()
  const [status, setStatus] = useState(user.status ?? '')
  const [bio, setBio] = useState(user.bio ?? '')
  const [cover, setCover] = useState(user.cover ?? null)
  const [errors, setErrors] = useState(NO_ERRORS)
  const [saved, setSaved] = useState(false)
  const [busy, setBusy] = useState(false)

  async function submit(e) {
    e.preventDefault()
    setBusy(true)
    setSaved(false)
    setErrors(NO_ERRORS)
    try {
      await updateProfile({ status, bio, cover })
      setSaved(true)
    } catch (err) {
      setErrors(toFormErrors(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="panel profile-look" onSubmit={submit} noValidate>
      <h2>{t('profile.look.title')}</h2>
      {saved && (
        <div className="alert alert-success" role="status">
          {t('profile.saved')}
        </div>
      )}
      <GeneralErrors errors={errors} />
      <fieldset className="cover-picker">
        <legend>{t('profile.cover')}</legend>
        {[null, ...COVERS].map((key) => (
          <label
            key={key ?? 'default'}
            className={`cover-swatch ${coverClass(key)}`}
            title={t(`profile.cover.${key ?? 'default'}`)}
          >
            <input
              type="radio"
              name="cover"
              className="visually-hidden"
              checked={cover === key}
              aria-label={t(`profile.cover.${key ?? 'default'}`)}
              onChange={() => setCover(key)}
            />
          </label>
        ))}
        <FieldError error={errors.fields.cover} />
      </fieldset>
      <div className="form-group">
        <label htmlFor="profile-status">{t('profile.status')}</label>
        <input
          id="profile-status"
          className={errors.fields.status ? 'input is-invalid' : 'input'}
          maxLength={80}
          placeholder={t('profile.status.placeholder')}
          value={status}
          onChange={(e) => setStatus(e.target.value)}
        />
        <FieldError error={errors.fields.status} />
      </div>
      <div className="form-group">
        <label htmlFor="profile-bio">{t('profile.bio')}</label>
        <textarea
          id="profile-bio"
          className={errors.fields.bio ? 'input is-invalid' : 'input'}
          rows={3}
          maxLength={300}
          value={bio}
          onChange={(e) => setBio(e.target.value)}
        />
        <div className="muted small counter">{bio.length} / 300</div>
        <FieldError error={errors.fields.bio} />
      </div>
      <button type="submit" className="btn btn-primary" disabled={busy}>
        {t('profile.save')}
      </button>
    </form>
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
