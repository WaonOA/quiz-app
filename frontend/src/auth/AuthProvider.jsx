import { useQueryClient } from '@tanstack/react-query'
import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { api, refresh } from '../api/client'
import { isLang } from '../i18n/i18n'
import { useI18n } from '../i18n/I18nProvider'
import { clearTokens, getRefresh, onLogout, setTokens } from './tokens'

const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const { lang, setLang } = useI18n()
  const queryClient = useQueryClient()
  const [user, setUser] = useState(null)
  const [ready, setReady] = useState(false)

  const signedIn = useCallback(
    (data) => {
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
          const me = await api('/me')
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
    async (email, password) => {
      signedIn(await api('/auth/login', { method: 'POST', json: { email, password, language: lang } }))
    },
    [lang, signedIn],
  )

  const register = useCallback(
    async (form) => {
      signedIn(await api('/auth/register', { method: 'POST', json: { ...form, language: lang } }))
    },
    [lang, signedIn],
  )

  /** A temporary account for one Live game. */
  const joinAsGuest = useCallback(
    async (pin, nickname, avatar) => {
      signedIn(await api('/auth/guest', { method: 'POST', json: { pin, nickname, avatar, language: lang } }))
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
    async (next) => {
      setLang(next)
      if (user) setUser(await api('/me', { method: 'PATCH', json: { language: next } }))
    },
    [setLang, user],
  )

  const changeName = useCallback(async (fullName) => {
    setUser(await api('/me/name', { method: 'PUT', json: { fullName } }))
  }, [])

  const changeAvatar = useCallback(async (avatar) => {
    setUser(await api('/me/avatar', { method: 'PUT', json: { avatar } }))
  }, [])

  const updateProfile = useCallback(async (profile) => {
    setUser(await api('/me/profile', { method: 'PUT', json: profile }))
  }, [])

  const changeAvatarImage = useCallback(async (file) => {
    const body = new FormData()
    body.append('file', file)
    setUser(await api('/me/avatar-image', { method: 'POST', body }))
  }, [])

  const removeAvatarImage = useCallback(async () => {
    setUser(await api('/me/avatar-image', { method: 'DELETE' }))
  }, [])

  /** Other devices are signed out by the server; this tab keeps going with the new token pair. */
  const changePassword = useCallback(async (currentPassword, newPassword) => {
    const data = await api('/me/password', { method: 'POST', json: { currentPassword, newPassword } })
    setTokens(data.accessToken, data.refreshToken)
    setUser(data.user)
  }, [])

  const value = useMemo(
    () => ({
      user,
      ready,
      login,
      register,
      joinAsGuest,
      logout,
      updateLanguage,
      changeName,
      changeAvatar,
      updateProfile,
      changeAvatarImage,
      removeAvatarImage,
      changePassword,
    }),
    [
      user,
      ready,
      login,
      register,
      joinAsGuest,
      logout,
      updateLanguage,
      changeName,
      changeAvatar,
      changePassword,
      updateProfile,
      changeAvatarImage,
      removeAvatarImage,
    ],
  )
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const value = useContext(AuthContext)
  if (!value) throw new Error('useAuth must be used inside <AuthProvider>')
  return value
}
