// Access token lives only in memory; the refresh token survives reloads in localStorage.
const REFRESH_KEY = 'quiz.refresh'

let accessToken = null
const logoutListeners = new Set()

export function getAccess() {
  return accessToken
}

export function getRefresh() {
  return localStorage.getItem(REFRESH_KEY)
}

export function setTokens(access, refresh) {
  accessToken = access
  localStorage.setItem(REFRESH_KEY, refresh)
}

export function clearTokens() {
  accessToken = null
  localStorage.removeItem(REFRESH_KEY)
}

/** Called when the session is lost (refresh failed). Returns an unsubscribe function. */
export function onLogout(listener) {
  logoutListeners.add(listener)
  return () => logoutListeners.delete(listener)
}

export function forceLogout() {
  clearTokens()
  logoutListeners.forEach((listener) => listener())
}
