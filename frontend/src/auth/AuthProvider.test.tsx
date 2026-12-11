import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, expect, test } from 'vitest'
import { I18nProvider, useI18n } from '../i18n/I18nProvider'
import { server } from '../test/server'
import { clearTokens, getRefresh, setTokens } from './tokens'
import { AuthProvider, useAuth } from './AuthProvider'

afterEach(() => clearTokens())

const user = { id: 7, fullName: 'Aru Teacher', email: 't@iitu.kz', role: 'TEACHER', language: 'kk' }

let auth: ReturnType<typeof useAuth>
function Probe() {
  auth = useAuth()
  const { lang } = useI18n()
  return (
    <div>
      <span data-testid="ready">{String(auth.ready)}</span>
      <span data-testid="user">{auth.user?.fullName ?? 'none'}</span>
      <span data-testid="lang">{lang}</span>
    </div>
  )
}

let queryClient: QueryClient
function renderAuth() {
  queryClient = new QueryClient()
  return render(
    <QueryClientProvider client={queryClient}>
      <I18nProvider>
        <AuthProvider>
          <Probe />
        </AuthProvider>
      </I18nProvider>
    </QueryClientProvider>,
  )
}

test('login stores the user and switches to their language', async () => {
  let sentLanguage: unknown
  server.use(
    http.post('/api/v1/auth/login', async ({ request }) => {
      sentLanguage = ((await request.json()) as { language: string }).language
      return HttpResponse.json({ accessToken: 'A', refreshToken: 'R', expiresIn: 900, user })
    }),
  )
  localStorage.setItem('quiz.lang', 'en')
  renderAuth()
  await waitFor(() => expect(screen.getByTestId('ready')).toHaveTextContent('true'))
  await act(() => auth.login('t@iitu.kz', 'secret'))
  expect(sentLanguage).toBe('en')
  expect(screen.getByTestId('user')).toHaveTextContent('Aru Teacher')
  expect(screen.getByTestId('lang')).toHaveTextContent('kk')
  expect(getRefresh()).toBe('R')
})

test('startup restores the session from the refresh token', async () => {
  localStorage.setItem('quiz.refresh', 'R')
  server.use(
    http.post('/api/v1/auth/refresh', () =>
      HttpResponse.json({ accessToken: 'A2', refreshToken: 'R2', expiresIn: 900, user }),
    ),
    http.get('/api/v1/me', ({ request }) =>
      request.headers.get('Authorization') === 'Bearer A2'
        ? HttpResponse.json(user)
        : new HttpResponse(null, { status: 401 }),
    ),
  )
  renderAuth()
  await waitFor(() => expect(screen.getByTestId('user')).toHaveTextContent('Aru Teacher'))
  expect(screen.getByTestId('ready')).toHaveTextContent('true')
})

test('startup without a refresh token is ready with no user', async () => {
  renderAuth()
  await waitFor(() => expect(screen.getByTestId('ready')).toHaveTextContent('true'))
  expect(screen.getByTestId('user')).toHaveTextContent('none')
})

test('logout clears the user and the tokens', async () => {
  setTokens('A', 'R')
  let loggedOutWith: unknown
  server.use(
    http.post('/api/v1/auth/refresh', () =>
      HttpResponse.json({ accessToken: 'A', refreshToken: 'R', expiresIn: 900, user }),
    ),
    http.get('/api/v1/me', () => HttpResponse.json(user)),
    http.post('/api/v1/auth/logout', async ({ request }) => {
      loggedOutWith = await request.json()
      return new HttpResponse(null, { status: 204 })
    }),
  )
  renderAuth()
  await waitFor(() => expect(screen.getByTestId('user')).toHaveTextContent('Aru Teacher'))
  await act(() => auth.logout())
  expect(screen.getByTestId('user')).toHaveTextContent('none')
  expect(getRefresh()).toBeNull()
  expect(loggedOutWith).toEqual({ refreshToken: 'R' })
})

test('cached data of one user is gone after logout and after the next login', async () => {
  server.use(
    http.post('/api/v1/auth/login', () =>
      HttpResponse.json({ accessToken: 'A', refreshToken: 'R', expiresIn: 900, user }),
    ),
    http.post('/api/v1/auth/logout', () => new HttpResponse(null, { status: 204 })),
  )
  renderAuth()
  await waitFor(() => expect(screen.getByTestId('ready')).toHaveTextContent('true'))
  queryClient.setQueryData(['attempts'], ['first user'])
  await act(() => auth.logout())
  expect(queryClient.getQueryData(['attempts'])).toBeUndefined()

  queryClient.setQueryData(['attempts'], ['stale'])
  await act(() => auth.login('t@iitu.kz', 'secret123'))
  expect(queryClient.getQueryData(['attempts'])).toBeUndefined()
})
