import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student } from '../test/renderApp'

test('the name in the top bar opens the profile, where the name can be changed', async () => {
  signIn(student)
  server.use(
    http.put('/api/v1/me/name', async ({ request }) => {
      const { fullName } = await request.json()
      return HttpResponse.json({ ...student, fullName: fullName.trim() })
    }),
    http.get('/api/v1/quizzes', () =>
      HttpResponse.json({ items: [], page: 0, size: 12, totalItems: 0, totalPages: 0 }),
    ),
    http.get('/api/v1/categories', () => HttpResponse.json([])),
  )
  renderApp('/dashboard')
  await userEvent.click(await screen.findByRole('link', { name: /Dana Student/ }))
  const name = await screen.findByLabelText('Full name')
  expect(name).toHaveValue('Dana Student')
  await userEvent.clear(name)
  await userEvent.type(name, 'Dana Nurlanova')
  await userEvent.click(screen.getByRole('button', { name: 'Save name' }))
  expect(await screen.findByText('Name saved.')).toBeInTheDocument()
  expect(within(document.querySelector('header')).getByText('Dana Nurlanova')).toBeInTheDocument()
})

test('a wrong current password is shown under its field; a right one keeps this tab signed in', async () => {
  signIn(student)
  server.use(
    http.post('/api/v1/me/password', async ({ request }) => {
      const body = await request.json()
      if (body.currentPassword !== 'password123') {
        return HttpResponse.json(
          {
            status: 400,
            code: 'validation.form.fixFields',
            args: [],
            fieldErrors: [{ field: 'currentPassword', code: 'validation.currentPassword.wrong', args: [] }],
          },
          { status: 400 },
        )
      }
      return HttpResponse.json({ accessToken: 'A2', refreshToken: 'R2', expiresIn: 900, user: student })
    }),
  )
  renderApp('/profile')
  await userEvent.type(await screen.findByLabelText('Current password'), 'nope-nope')
  await userEvent.type(screen.getByLabelText('New password'), 'brand-new-pass')
  await userEvent.click(screen.getByRole('button', { name: 'Change password' }))
  expect(await screen.findByText('The current password is wrong.')).toBeInTheDocument()
  expect(screen.getByLabelText('Current password')).toHaveClass('is-invalid')

  await userEvent.clear(screen.getByLabelText('Current password'))
  await userEvent.type(screen.getByLabelText('Current password'), 'password123')
  await userEvent.click(screen.getByRole('button', { name: 'Change password' }))
  expect(await screen.findByText('Password changed. Other devices have been signed out.')).toBeInTheDocument()
  expect(localStorage.getItem('quiz.refresh')).toBe('R2')
  expect(screen.getByLabelText('Current password')).toHaveValue('')
})

test('a chosen avatar is saved at once and shown instead of the initials', async () => {
  signIn(student)
  let sent = null
  server.use(
    http.put('/api/v1/me/avatar', async ({ request }) => {
      sent = await request.json()
      return HttpResponse.json({ ...student, avatar: sent.avatar })
    }),
  )
  renderApp('/profile')
  const fox = await screen.findByRole('button', { name: '🦊' })
  await userEvent.click(fox)
  await waitFor(() => expect(fox).toHaveAttribute('aria-pressed', 'true'))
  expect(sent).toEqual({ avatar: '🦊' })
})
