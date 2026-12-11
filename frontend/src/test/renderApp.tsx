import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { routes } from '../app/router'
import { AuthProvider } from '../auth/AuthProvider'
import { I18nProvider } from '../i18n/I18nProvider'
import type { Me } from '../api/types'
import { server } from './server'

export const teacher: Me = { id: 1, fullName: 'Aru Teacher', email: 't@iitu.kz', role: 'TEACHER', language: 'en' }
export const student: Me = { id: 2, fullName: 'Dana Student', email: 's@iitu.kz', role: 'STUDENT', language: 'en' }

/** Signs the given user in through the startup refresh, so pages render as for a real session. */
export function signIn(user: Me) {
  localStorage.setItem('quiz.refresh', 'R')
  server.use(
    http.post('/api/v1/auth/refresh', () =>
      HttpResponse.json({ accessToken: 'A', refreshToken: 'R', expiresIn: 900, user }),
    ),
    http.get('/api/v1/me', () => HttpResponse.json(user)),
  )
}

/** Renders the whole app at the given path with fresh providers. */
export function renderApp(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } })
  const result = render(
    <QueryClientProvider client={queryClient}>
      <I18nProvider>
        <AuthProvider>
          <RouterProvider router={router} />
        </AuthProvider>
      </I18nProvider>
    </QueryClientProvider>,
  )
  return { ...result, router }
}
