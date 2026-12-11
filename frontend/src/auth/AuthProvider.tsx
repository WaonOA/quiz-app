import { useQueryClient } from '@tanstack/react-query'
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api, refresh } from '../api/client'
import type { AuthResponse, Me, RegisterRequest } from '../api/types'
import { isLang, type Lang } from '../i18n/i18n'
import { useI18n } from '../i18n/I18nProvider'
import { clearTokens, getRefresh, onLogout, setTokens } from './tokens'

interface AuthValue {
  user: Me | null
  /** False until the startup session check has finished. */
  ready: boolean
  login: (email: string, password: string) => Promise<void>
  register: (form: RegisterRequest) => Promise<void>
  logout: () => Promise<void>
  updateLanguage: (lang: Lang) => Promise<void>
}

const AuthContext = createContext<AuthValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const { lang, setLang } = useI18n()
  const queryClient = useQueryClient()
  const [user, setUser] = useState<Me | null>(null)
  const [ready, setReady] = useState(false)

  const signedIn = useCallback(
    (data: AuthResponse) => {
      setTokens(data.accessToken, data.refreshToken)
      queryClient.clear() // nothing cached for the previous user may show up
      setUser(data.user)
      if (isLang(data.user.language)) setLang(data.user.language)
    },
    [setLang, queryClient],
  )

  useEffect(
    () =>
      onLogout(() => {
        queryClient.clear()
        setUser(null)
      }),
    [queryClient],
  )

  useEffect(() => {
    let cancelled = false
    ;(async () => {
      if (getRefresh() && (await refresh())) {
        try {
          const me = await api<Me>('/me')
          if (!cancelled) {
            setUser(me)
            if (isLang(me.language)) setLang(me.language)
          }
        } catch {
          /* session lost: stay signed out */
        }
      }
      if (!cancelled) setReady(true)
    })()
    return () => {
      cancelled = true
    }
  }, [setLang])

  const login = useCallback(
    async (email: string, password: string) => {
      signedIn(await api<AuthResponse>('/auth/login', { method: 'POST', json: { email, password, language: lang } }))
    },
    [lang, signedIn],
  )

  const register = useCallback(
    async (form: RegisterRequest) => {
      signedIn(await api<AuthResponse>('/auth/register', { method: 'POST', json: { ...form, language: lang } }))
    },
    [lang, signedIn],
  )

  const logout = useCallback(async () => {
    const token = getRefresh()
    try {
      if (token) await api('/auth/logout', { method: 'POST', json: { refreshToken: token } })
    } finally {
      clearTokens()
      queryClient.clear()
      setUser(null)
    }
  }, [queryClient])

  const updateLanguage = useCallback(
    async (next: Lang) => {
      setLang(next)
      if (user) setUser(await api<Me>('/me', { method: 'PATCH', json: { language: next } }))
    },
    [setLang, user],
  )

  const value = useMemo(
    () => ({ user, ready, login, register, logout, updateLanguage }),
    [user, ready, login, register, logout, updateLanguage],
  )
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthValue {
  const value = useContext(AuthContext)
  if (!value) throw new Error('useAuth must be used inside <AuthProvider>')
  return value
}
