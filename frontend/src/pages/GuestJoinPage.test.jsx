import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student } from '../test/renderApp'

beforeEach(() => localStorage.setItem('quiz.lang', 'en'))

const guest = { ...student, id: 9, fullName: 'Aru', guest: true }
const joined = () => http.post('/api/v1/live/join', () => HttpResponse.json({ sessionId: 5 }))

test('a guest joins by the link with the PIN and a name', async () => {
  let sent = null
  server.use(
    http.post('/api/v1/auth/guest', async ({ request }) => {
      sent = await request.json()
      return HttpResponse.json({ accessToken: 'A', refreshToken: 'R', expiresIn: 900, user: guest }, { status: 201 })
    }),
    joined(),
  )
  const { router } = renderApp('/join?pin=123456')
  await userEvent.type(await screen.findByLabelText('Your name'), 'Aru')
  await userEvent.click(screen.getByRole('button', { name: 'Join the game' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/live/5/play'))
  expect(sent).toMatchObject({ pin: '123456', nickname: 'Aru' })
})

test('a taken name is shown under the field', async () => {
  server.use(
    http.post('/api/v1/auth/guest', () =>
      HttpResponse.json(
        {
          status: 400,
          code: 'validation.form.fixFields',
          args: [],
          fieldErrors: [{ field: 'nickname', code: 'validation.nickname.taken', args: [] }],
        },
        { status: 400 },
      ),
    ),
  )
  renderApp('/join?pin=123456')
  await userEvent.type(await screen.findByLabelText('Your name'), 'Aru')
  await userEvent.click(screen.getByRole('button', { name: 'Join the game' }))
  expect(await screen.findByText('Someone in this game already has this name.')).toBeInTheDocument()
})

test('a signed-in student joins as themselves', async () => {
  signIn(student)
  server.use(joined())
  const { router } = renderApp('/join?pin=123456')
  await userEvent.click(await screen.findByRole('button', { name: 'Join the game' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/live/5/play'))
})

test('a guest has nothing but the Live game', async () => {
  signIn(guest)
  const { router } = renderApp('/dashboard')
  await waitFor(() => expect(router.state.location.pathname).toBe('/join'))
})
