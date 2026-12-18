import { Link, NavLink, useNavigate } from 'react-router'
import { useAuth } from '../auth/AuthProvider'
import { Avatar } from '../components/Avatar'
import { useI18n } from '../i18n/I18nProvider'
import { TopControls } from './TopControls'

const tabClass = ({ isActive }) => `nav-tab${isActive ? ' active' : ''}`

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

        {user && !user.guest && (
          <nav className="nav-tabs" aria-label={t('nav.main')}>
            <NavLink className={tabClass} to="/dashboard">
              {t('nav.dashboard')}
            </NavLink>
            <NavLink className={tabClass} to="/classes">
              {t('nav.classes')}
            </NavLink>
            <NavLink className={tabClass} to="/sets">
              {t('sets.title')}
            </NavLink>
            {user.role === 'STUDENT' && (
              <>
                <NavLink className={tabClass} to="/attempts">
                  {t('nav.attempts')}
                </NavLink>
                <NavLink className={tabClass} to="/review">
                  {t('nav.review')}
                </NavLink>
              </>
            )}
            {user.role === 'TEACHER' && (
              <NavLink className={tabClass} to="/statistics">
                {t('nav.statistics')}
              </NavLink>
            )}
            <NavLink className={tabClass} to="/search">
              {t('nav.search')}
            </NavLink>
          </nav>
        )}

        <div className="nav-right">
          <TopControls />
          {user ? (
            <div className="nav-user">
              <Link className="nav-user-link" to="/profile" title={t('profile.title')}>
                <Avatar avatar={user.avatar} image={user.avatarImage} name={user.fullName} className="nav-avatar" />
                <div className="nav-user-info">
                  <div className="nav-user-name">{user.fullName}</div>
                  <div className="nav-user-role">{t(user.guest ? 'guest.role' : `enum.role.${user.role}`)}</div>
                </div>
              </Link>
              <button type="button" className="nav-logout" onClick={() => void onLogout()}>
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
