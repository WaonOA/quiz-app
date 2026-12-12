import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp } from '../test/renderApp'

beforeEach(() => localStorage.setItem('quiz.lang', 'en'))

test('the login page leads to the letter with the link', async () => {
  let sent = null
  server.use(
    http.post('/api/v1/auth/forgot-password', async ({ request }) => {
      sent = await request.json()
      return new HttpResponse(null, { status: 204 })
    }),
  )
  renderApp('/login')
  await userEvent.click(await screen.findByRole('link', { name: 'Forgot your password?' }))
  await userEvent.type(await screen.findByLabelText('Email'), 'aru@quiz.test')
  await userEvent.click(screen.getByRole('button', { name: 'Send the link' }))
  expect(await screen.findByRole('status')).toHaveTextContent('If this email has an account')
  expect(sent).toEqual({ email: 'aru@quiz.test' })
})

test('an old link is refused, a good one saves the password', async () => {
  let sent = null
  server.use(
    http.post('/api/v1/auth/reset-password', async ({ request }) => {
      const first = sent === null
      sent = await request.json()
      return first
        ? HttpResponse.json({ status: 409, code: 'error.reset.invalid', args: [], fieldErrors: [] }, { status: 409 })
        : new HttpResponse(null, { status: 204 })
    }),
  )
  renderApp('/reset#tok-1')
  await userEvent.type(await screen.findByLabelText('New password'), 'second-pass')
  await userEvent.click(screen.getByRole('button', { name: 'Save the password' }))
  expect(await screen.findByText(/link is no longer valid/)).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Save the password' }))
  expect(await screen.findByRole('status')).toHaveTextContent('password is saved')
  expect(sent).toEqual({ token: 'tok-1', newPassword: 'second-pass' })
})
