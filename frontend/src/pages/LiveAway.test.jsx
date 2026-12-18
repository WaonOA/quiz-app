import { act, screen, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { beforeEach, expect, test, vi } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student, teacher } from '../test/renderApp'

const socket = vi.hoisted(() => ({ handlers: {}, sent: [] }))
vi.mock('../live/useLiveSocket', () => ({
  useLiveSocket: (handlers) => {
    socket.handlers = handlers
    return {
      status: 'connected',
      send: (destination) => {
        socket.sent.push(destination)
        return true
      },
    }
  },
}))

beforeEach(() => {
  localStorage.setItem('quiz.lang', 'en')
  socket.sent = []
})

function setVisibility(state) {
  Object.defineProperty(document, 'visibilityState', { configurable: true, get: () => state })
  act(() => {
    document.dispatchEvent(new Event('visibilitychange'))
  })
}

const question = {
  questionId: 1,
  index: 0,
  total: 2,
  type: 'SINGLE_CHOICE',
  text: '2 + 2?',
  timeLimitSeconds: 60,
  remainingMillis: 60000,
  options: [
    { id: 1, letter: 'A', text: '4' },
    { id: 2, letter: 'B', text: '5' },
  ],
}

test('a player who leaves the game page is reported, but not in the lobby', async () => {
  signIn(student)
  server.use(http.get('/api/v1/live/5/player', () => HttpResponse.json({ sessionId: 5, quizTitle: 'Lesson' })))
  renderApp('/live/5/play')
  await screen.findByText('Lesson')
  try {
    setVisibility('hidden')
    setVisibility('visible')
    expect(socket.sent).not.toContain('/app/live/5/left')

    act(() => socket.handlers['/topic/live/5/question'](question))
    expect(screen.getByText('Your teacher sees if you leave this page during the game.')).toBeInTheDocument()
    setVisibility('hidden')
    setVisibility('visible')
    expect(socket.sent.filter((d) => d === '/app/live/5/left')).toHaveLength(1)
    expect(screen.getByText('You left the page (1 so far). Your teacher will see this.')).toBeInTheDocument()
  } finally {
    setVisibility('visible')
  }
})

test('the host sees who left the game page and how often', async () => {
  signIn(teacher)
  server.use(
    http.get('/api/v1/live/5/host', () => HttpResponse.json({ sessionId: 5, quizTitle: 'Lesson', pin: '123456' })),
  )
  renderApp('/live/5/host')
  await screen.findByText('Lesson')
  expect(screen.queryByRole('region', { name: 'Left the game page' })).not.toBeInTheDocument()
  act(() => socket.handlers['/topic/live/5/question'](question))
  act(() =>
    socket.handlers['/topic/live/5/away']({
      entries: [
        { participantId: 7, nickname: 'Dana', count: 2 },
        { participantId: 8, nickname: 'Timur', count: 1 },
      ],
    }),
  )
  const away = screen.getByRole('region', { name: 'Left the game page' })
  expect(within(away).getByText('Dana').closest('li')).toHaveTextContent('Dana⚠ 2')
  expect(within(away).getByText('Timur').closest('li')).toHaveTextContent('Timur⚠ 1')
})
