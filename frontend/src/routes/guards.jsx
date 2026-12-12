import { Navigate, Outlet, useLocation } from 'react-router'
import { useAuth } from '../auth/AuthProvider'
import { ErrorPage } from '../pages/ErrorPage'

/** Signed-in users only; others go to /login. Renders nothing until the startup session check is done. */
export function RequireAuth() {
  const { user, ready } = useAuth()
  const location = useLocation()
  if (!ready) return null
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  // A guest has an account only for the Live game they joined.
  if (user.guest && !location.pathname.startsWith('/live/')) return <Navigate to="/join" replace />
  return <Outlet />
}

/** One role only; the other role sees 403. */
export function RequireRole({ role }) {
  const { user } = useAuth()
  return user?.role === role ? <Outlet /> : <ErrorPage status={403} />
}

/** Login and registration: a signed-in user goes to the dashboard; a guest may get a real account. */
export function GuestOnly() {
  const { user, ready } = useAuth()
  if (!ready) return null
  return user && !user.guest ? <Navigate to="/dashboard" replace /> : <Outlet />
}
