import { useI18n } from '../i18n/I18nProvider'
import { coverClass } from '../utils/covers'
import { Avatar } from './Avatar'

/** The cover with the avatar, name, role and status; the same on the own profile and on someone's page. */
export function ProfileHero({ person, heading = false, details, children }) {
  const { t } = useI18n()
  const Name = heading ? 'h1' : 'div'
  return (
    <section className={`profile-hero ${coverClass(person.cover)}`}>
      <div className="profile-cover" aria-hidden="true" />
      <div className="profile-hero-body">
        <Avatar avatar={person.avatar} image={person.avatarImage} name={person.fullName} className="profile-avatar" />
        <div className="profile-hero-text">
          <Name className="profile-name">{person.fullName}</Name>
          {person.status && <div className="profile-status">{person.status}</div>}
          <div className="muted small">
            {details ? `${details} · ` : ''}
            {t(`enum.role.${person.role}`)}
          </div>
        </div>
        {children && <div className="profile-hero-actions">{children}</div>}
      </div>
    </section>
  )
}
