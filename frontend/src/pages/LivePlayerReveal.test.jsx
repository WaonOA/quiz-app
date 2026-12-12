import { act, screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { beforeEach, expect, test, vi } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student } from '../test/renderApp'

const socket = vi.hoisted(() => ({ handlers: {} }))
vi.mock('../live/useLiveSocket', () => ({
  useLiveSocket: (handlers) => {
    socket.handlers = handlers
    return { status: 'connected', send: () => true }
  },
}))

beforeEach(() => localStorage.setItem('quiz.lang', 'en'))

test('after a poll there is no "correct answer" and no waiting for others', async () => {
  signIn(student)
  server.use(http.get('/api/v1/live/5/player', () => HttpResponse.json({ sessionId: 5, quizTitle: 'Lesson' })))
  renderApp('/live/5/play')
  await screen.findByText('Lesson')
  const question = {
    questionId: 1,
    index: 0,
    total: 1,
    type: 'POLL',
    text: 'Like it?',
    timeLimitSeconds: 60,
    remainingMillis: 60000,
    options: [
      { id: 1, letter: 'A', text: 'Yes' },
      { id: 2, letter: 'B', text: 'No' },
    ],
  }
  act(() => socket.handlers['/user/queue/live/question'](question))
  act(() =>
    socket.handlers['/user/queue/live/reveal']({ questionId: 1, correctOptionIds: [], correctTexts: [], last: true }),
  )
  act(() =>
    socket.handlers['/user/queue/live/result']({
      eligible: true,
      answered: true,
      graded: false,
      correct: false,
      points: 0,
      score: 0,
      place: 1,
      participants: 1,
    }),
  )
  expect(screen.getByText('Answer received')).toBeInTheDocument()
  expect(screen.queryByText('Correct answer:')).not.toBeInTheDocument()
})
