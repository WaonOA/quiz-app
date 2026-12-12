import { Link } from 'react-router'
import { TopControls } from './TopControls'

/** One centred card for the pages that work without signing in. */
export function AuthShell({ children }) {
  return (
    <div className="auth-shell">
      <header className="auth-top">
        <Link className="logo" to="/login">
          <span>!</span>Quiz
        </Link>
        <TopControls />
      </header>
      <main className="auth-main guest-join">{children}</main>
    </div>
  )
}
