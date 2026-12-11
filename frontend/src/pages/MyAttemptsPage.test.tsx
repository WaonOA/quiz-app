import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, expect, test } from 'vitest'
import type { MyAttempts } from '../api/types'
import { server } from '../test/server'
import { renderApp, signIn, student } from '../test/renderApp'

beforeEach(() => signIn(student))

const data: MyAttempts = {
  totalAttempts: 2, averageScore: 70, bestScore: 90,
  rows: [
    { attemptId: 31, quizTitle: 'Algebra', categoryCode: 'math', categoryName: 'Math',
      finishedAt: '2026-12-01T10:15:00', scorePercent: 90, timeSpentSeconds: 95, live: true },
  ],
}

test('no attempts shows the empty state with a link to the dashboard', async () => {
  server.use(http.get('/api/v1/attempts', () => HttpResponse.json({ totalAttempts: 0, averageScore: 0, bestScore: 0, rows: [] })))
  renderApp('/attempts')
  expect(await screen.findByText('No attempts yet')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Browse quizzes' })).toHaveAttribute('href', '/dashboard')
})

test('attempts are listed with summary, time and a link to the result', async () => {
  server.use(http.get('/api/v1/attempts', () => HttpResponse.json(data)))
  renderApp('/attempts')
  expect(await screen.findByText('Algebra')).toBeInTheDocument()
  expect(screen.getByText('70%')).toBeInTheDocument()
  expect(screen.getByText('1:35')).toBeInTheDocument()
  expect(screen.getByText('Live')).toBeInTheDocument()
  expect(screen.getByText(/2026/)).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'View' })).toHaveAttribute('href', '/attempts/31')
})

test('changing the period reloads with it and keeps it in the address', async () => {
  const periods: (string | null)[] = []
  server.use(
    http.get('/api/v1/attempts', ({ request }) => {
      periods.push(new URL(request.url).searchParams.get('period'))
      return HttpResponse.json(data)
    }),
  )
  const { router } = renderApp('/attempts')
  await userEvent.selectOptions(await screen.findByLabelText('Date'), 'WEEK')
  await waitFor(() => expect(periods.at(-1)).toBe('WEEK'))
  expect(router.state.location.search).toContain('period=WEEK')
})

test('search applies the typed title', async () => {
  const queries: (string | null)[] = []
  server.use(
    http.get('/api/v1/attempts', ({ request }) => {
      queries.push(new URL(request.url).searchParams.get('q'))
      return HttpResponse.json({ ...data, rows: [] })
    }),
  )
  renderApp('/attempts')
  await userEvent.type(await screen.findByLabelText('Search'), 'alg')
  await userEvent.click(screen.getByRole('button', { name: 'Apply' }))
  await waitFor(() => expect(queries.at(-1)).toBe('alg'))
  expect(await screen.findByText('Nothing found')).toBeInTheDocument()
})
