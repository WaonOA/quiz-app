import { useI18n } from '../i18n/I18nProvider'
import { AVATARS } from '../utils/avatars'

/** "Aibergen Orazgali" → "AO" */
export function initials(name) {
  return (name ?? '')
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0].toUpperCase())
    .join('')
}

/** An uploaded picture, otherwise the chosen avatar, otherwise the initials. Decorative: the name is always next to it. */
export function Avatar({ avatar, image, name, className = '' }) {
  if (image) return <img className={`avatar avatar-image ${className}`} src={image} alt="" />
  return (
    <span className={`avatar${avatar ? ' picture' : ''} ${className}`} aria-hidden="true">
      {avatar || initials(name)}
    </span>
  )
}

export function AvatarPicker({ value, onChange }) {
  const { t } = useI18n()
  return (
    <div className="avatar-picker" role="group" aria-label={t('avatar.choose')}>
      <button type="button" aria-pressed={!value} title={t('avatar.none')} onClick={() => onChange(null)}>
        <span aria-hidden="true">Aa</span>
        <span className="visually-hidden">{t('avatar.none')}</span>
      </button>
      {AVATARS.map((a) => (
        <button key={a} type="button" aria-pressed={value === a} onClick={() => onChange(a)}>
          {a}
        </button>
      ))}
    </div>
  )
}
