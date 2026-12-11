import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, teacher } from '../test/renderApp'

beforeEach(() => localStorage.setItem('quiz.lang', 'en'))

const error = (status: number, code: string, fieldErrors: unknown[] = []) =>
  HttpResponse.json({ status, code, args: [], fieldErrors }, { status })

test('a wrong password shows the translated error', async () => {
  server.use(http.post('/api/v1/auth/login', () => error(401, 'auth.login.error')))
  renderApp('/login')
  await userEvent.type(await screen.findByLabelText('Email'), 't@iitu.kz')
  await userEvent.type(screen.getByLabelText('Password'), 'wrong')
  await userEvent.click(screen.getByRole('button', { name: 'Log in' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password.')
})

test('login opens the dashboard', async () => {
  server.use(
    http.post('/api/v1/auth/login', () =>
      HttpResponse.json({ accessToken: 'A', refreshToken: 'R', expiresIn: 900, user: teacher }),
    ),
  )
  const { router } = renderApp('/login')
  await userEvent.type(await screen.findByLabelText('Email'), 't@iitu.kz')
  await userEvent.type(screen.getByLabelText('Password'), 'secret')
  await userEvent.click(screen.getByRole('button', { name: 'Log in' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/dashboard'))
})

test('a taken email is shown under the email field', async () => {
  server.use(
    http.post('/api/v1/auth/register', () =>
      error(400, 'validation.form.fixFields', [{ field: 'email', code: 'validation.email.taken', args: [] }]),
    ),
  )
  renderApp('/register')
  await userEvent.type(await screen.findByLabelText('Full name'), 'Aru')
  await userEvent.type(screen.getByLabelText('Email'), 'taken@iitu.kz')
  await userEvent.type(screen.getByLabelText('Password'), 'secret12')
  await userEvent.click(screen.getByRole('button', { name: 'Create account' }))
  const email = screen.getByLabelText('Email')
  await waitFor(() => expect(email).toHaveClass('is-invalid'))
  expect(email.closest('.form-group')).toHaveTextContent('This email is already registered.')
})

test('registering as a teacher sends the role and opens the dashboard', async () => {
  let sent: Record<string, unknown> = {}
  server.use(
    http.post('/api/v1/auth/register', async ({ request }) => {
      sent = (await request.json()) as Record<string, unknown>
      return HttpResponse.json({ accessToken: 'A', refreshToken: 'R', expiresIn: 900, user: teacher }, { status: 201 })
    }),
  )
  const { router } = renderApp('/register')
  await userEvent.type(await screen.findByLabelText('Full name'), 'Aru Teacher')
  await userEvent.type(screen.getByLabelText('Email'), 't@iitu.kz')
  await userEvent.type(screen.getByLabelText('Password'), 'secret12')
  await userEvent.click(screen.getByLabelText('Teacher'))
  await userEvent.click(screen.getByRole('button', { name: 'Create account' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/dashboard'))
  expect(sent).toMatchObject({ fullName: 'Aru Teacher', email: 't@iitu.kz', password: 'secret12', role: 'TEACHER' })
})
