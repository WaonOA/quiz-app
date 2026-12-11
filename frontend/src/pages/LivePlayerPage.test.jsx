import { screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student } from '../test/renderApp'

test('a finished Live game says that it has ended instead of "page not found"', async () => {
  signIn(student)
  server.use(
    http.get('/api/v1/live/5/player', () =>
      HttpResponse.json({ status: 409, code: 'live.error.ended', args: [], fieldErrors: [] }, { status: 409 }),
    ),
  )
  renderApp('/live/5/play')
  expect(await screen.findByText('This live session has already ended.')).toBeInTheDocument()
  expect(screen.queryByText('404')).not.toBeInTheDocument()
})
