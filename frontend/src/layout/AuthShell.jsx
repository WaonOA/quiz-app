import { Link } from 'react-router'
import { LangSwitch } from './LangSwitch'

/** One centred card for the pages that work without signing in. */
export function AuthShell({ children }) {
  return (
    <div className="auth-shell">
      <header className="auth-top">
        <Link className="logo" to="/login">
          <span>!</span>Quiz
        </Link>
        <LangSwitch />
      </header>
      <main className="auth-main guest-join">{children}</main>
    </div>
  )
}
