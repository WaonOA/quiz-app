import { Link, NavLink, useNavigate } from 'react-router'
import { useAuth } from '../auth/AuthProvider'
import { useI18n } from '../i18n/I18nProvider'
import { LangSwitch } from './LangSwitch'

const tabClass = ({ isActive }: { isActive: boolean }) => `nav-tab${isActive ? ' active' : ''}`

export function Navbar() {
  const { user, logout } = useAuth()
  const { t } = useI18n()
  const navigate = useNavigate()

  async function onLogout() {
    try {
      await logout()
    } finally {
      navigate('/login')
    }
  }

  return (
    <header className="navbar">
      <div className="navbar-inner">
        <Link className="logo" to="/dashboard">
          <span>!</span>Quiz
        </Link>

        {user && (
          <nav className="nav-tabs" aria-label={t('nav.main')}>
            <NavLink className={tabClass} to="/dashboard">
              {t('nav.dashboard')}
            </NavLink>
            {user.role === 'STUDENT' && (
              <NavLink className={tabClass} to="/attempts">
                {t('nav.attempts')}
              </NavLink>
            )}
            {user.role === 'TEACHER' && (
              <NavLink className={tabClass} to="/statistics">
                {t('nav.statistics')}
              </NavLink>
            )}
          </nav>
        )}

        <div className="nav-right">
          <LangSwitch />
          {user ? (
            <div className="nav-user">
              <div className="nav-user-info">
                <div className="nav-user-name">{user.fullName}</div>
                <div className="nav-user-role">{t(`enum.role.${user.role}`)}</div>
              </div>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => void onLogout()}>
                {t('nav.logout')}
              </button>
            </div>
          ) : (
            <div className="nav-user">
              <Link className="btn btn-primary btn-sm" to="/login">
                {t('nav.login')}
              </Link>
            </div>
          )}
        </div>
      </div>
    </header>
  )
}
