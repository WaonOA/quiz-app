import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student, teacher } from '../test/renderApp'

test('a student sees My Attempts but not Statistics', async () => {
  signIn(student)
  renderApp('/dashboard')
  expect(await screen.findByRole('link', { name: 'My Attempts' })).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Statistics' })).not.toBeInTheDocument()
  expect(screen.getByText('Dana Student')).toBeInTheDocument()
  expect(screen.getByText('Student')).toBeInTheDocument()
})

test('a teacher sees Statistics but not My Attempts', async () => {
  signIn(teacher)
  renderApp('/dashboard')
  expect(await screen.findByRole('link', { name: 'Statistics' })).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'My Attempts' })).not.toBeInTheDocument()
})

test('switching to KZ changes the page language and saves it on the account', async () => {
  signIn(teacher)
  let patched: unknown
  server.use(
    http.patch('/api/v1/me', async ({ request }) => {
      patched = await request.json()
      return HttpResponse.json({ ...teacher, language: 'kk' })
    }),
  )
  renderApp('/dashboard')
  await screen.findByText('Aru Teacher')
  await userEvent.click(screen.getByRole('button', { name: 'KZ' }))
  await waitFor(() => expect(document.documentElement.lang).toBe('kk'))
  await waitFor(() => expect(patched).toEqual({ language: 'kk' }))
})

test('log out returns to the login page', async () => {
  signIn(student)
  server.use(http.post('/api/v1/auth/logout', () => new HttpResponse(null, { status: 204 })))
  const { router } = renderApp('/dashboard')
  await userEvent.click(await screen.findByRole('button', { name: 'Log out' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/login'))
})
