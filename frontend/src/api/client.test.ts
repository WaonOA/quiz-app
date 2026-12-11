import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, test, vi } from 'vitest'
import { server } from '../test/server'
import { clearTokens, getRefresh, onLogout, setTokens } from '../auth/tokens'
import { api, ApiError } from './client'

afterEach(() => clearTokens())

const authResponse = (access: string, refresh: string) => ({
  accessToken: access,
  refreshToken: refresh,
  expiresIn: 900,
  user: { id: 1, fullName: 'A', email: 'a@a.kz', role: 'STUDENT', language: 'ru' },
})

describe('api', () => {
  test('adds the bearer header', async () => {
    setTokens('A', 'R')
    let header: string | null = null
    server.use(
      http.get('/api/v1/me', ({ request }) => {
        header = request.headers.get('Authorization')
        return HttpResponse.json({ id: 1 })
      }),
    )
    await api('/me')
    expect(header).toBe('Bearer A')
  })

  test('parallel 401s share one refresh and both requests succeed', async () => {
    setTokens('A', 'R')
    let refreshCalls = 0
    const guarded = ({ request }: { request: Request }) =>
      request.headers.get('Authorization') === 'Bearer B'
        ? HttpResponse.json({ ok: true })
        : HttpResponse.json({ status: 401, code: 'auth.token.invalid', args: [], fieldErrors: [] }, { status: 401 })
    server.use(
      http.get('/api/v1/me', guarded),
      http.get('/api/v1/quizzes', guarded),
      http.post('/api/v1/auth/refresh', async ({ request }) => {
        refreshCalls++
        const body = (await request.json()) as { refreshToken: string }
        expect(body.refreshToken).toBe('R')
        return HttpResponse.json(authResponse('B', 'R2'))
      }),
    )
    const results = await Promise.all([api('/me'), api('/quizzes')])
    expect(results).toEqual([{ ok: true }, { ok: true }])
    expect(refreshCalls).toBe(1)
    expect(getRefresh()).toBe('R2')
  })

  test('a failed refresh logs out', async () => {
    setTokens('A', 'R')
    const loggedOut = vi.fn()
    const unsubscribe = onLogout(loggedOut)
    server.use(
      http.get('/api/v1/me', () =>
        HttpResponse.json({ status: 401, code: 'auth.token.invalid', args: [], fieldErrors: [] }, { status: 401 }),
      ),
      http.post('/api/v1/auth/refresh', () =>
        HttpResponse.json({ status: 401, code: 'auth.token.invalid', args: [], fieldErrors: [] }, { status: 401 }),
      ),
    )
    await expect(api('/me')).rejects.toMatchObject({ status: 401 })
    expect(getRefresh()).toBeNull()
    expect(loggedOut).toHaveBeenCalledOnce()
    unsubscribe()
  })

  test('an error carries the API error body', async () => {
    server.use(
      http.post('/api/v1/auth/register', () =>
        HttpResponse.json(
          {
            status: 400,
            code: 'validation.form.fixFields',
            args: [],
            fieldErrors: [{ field: 'title', code: 'validation.quiz.titleRequired', args: [] }],
          },
          { status: 400 },
        ),
      ),
    )
    const error = await api('/auth/register', { method: 'POST', json: {} }).catch((e: unknown) => e)
    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).body.fieldErrors[0].field).toBe('title')
  })

  test('204 resolves to undefined', async () => {
    server.use(http.post('/api/v1/auth/logout', () => new HttpResponse(null, { status: 204 })))
    await expect(api('/auth/logout', { method: 'POST', json: {} })).resolves.toBeUndefined()
  })

  test('a server error during refresh keeps the session', async () => {
    setTokens('A', 'R')
    const loggedOut = vi.fn()
    const unsubscribe = onLogout(loggedOut)
    server.use(
      http.get('/api/v1/me', () =>
        HttpResponse.json({ status: 401, code: 'auth.token.invalid', args: [], fieldErrors: [] }, { status: 401 }),
      ),
      http.post('/api/v1/auth/refresh', () => new HttpResponse('Bad Gateway', { status: 502 })),
    )
    await expect(api('/me')).rejects.toBeInstanceOf(ApiError)
    expect(loggedOut).not.toHaveBeenCalled()
    expect(getRefresh()).toBe('R')
    unsubscribe()
  })

  test('a 401 with no refresh token left (logged out elsewhere) logs out', async () => {
    setTokens('A', 'R')
    localStorage.removeItem('quiz.refresh')
    const loggedOut = vi.fn()
    const unsubscribe = onLogout(loggedOut)
    server.use(
      http.get('/api/v1/me', () =>
        HttpResponse.json({ status: 401, code: 'auth.token.invalid', args: [], fieldErrors: [] }, { status: 401 }),
      ),
    )
    await expect(api('/me')).rejects.toBeInstanceOf(ApiError)
    expect(loggedOut).toHaveBeenCalled()
    unsubscribe()
  })
})
