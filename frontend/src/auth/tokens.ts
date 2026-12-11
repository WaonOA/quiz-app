// Access token lives only in memory; the refresh token survives reloads in localStorage.
const REFRESH_KEY = 'quiz.refresh'

let accessToken: string | null = null
const logoutListeners = new Set<() => void>()

export function getAccess(): string | null {
  return accessToken
}

export function getRefresh(): string | null {
  return localStorage.getItem(REFRESH_KEY)
}

export function setTokens(access: string, refresh: string): void {
  accessToken = access
  localStorage.setItem(REFRESH_KEY, refresh)
}

export function clearTokens(): void {
  accessToken = null
  localStorage.removeItem(REFRESH_KEY)
}

/** Called when the session is lost (refresh failed). Returns an unsubscribe function. */
export function onLogout(listener: () => void): () => void {
  logoutListeners.add(listener)
  return () => logoutListeners.delete(listener)
}

export function forceLogout(): void {
  clearTokens()
  logoutListeners.forEach((listener) => listener())
}
