import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student } from '../test/renderApp'

const question = {
  questionId: 9,
  quizTitle: 'Algebra',
  type: 'SINGLE_CHOICE',
  text: '6 x 7',
  imageUrl: null,
  options: [
    { id: 1, letter: 'A', text: '48' },
    { id: 2, letter: 'B', text: '42' },
  ],
  matches: [],
}

beforeEach(() => signIn(student))

test('a wrong answer shows the right one and the question comes again', async () => {
  const sent = []
  let left = 1
  server.use(
    http.get('/api/v1/review', () =>
      HttpResponse.json({
        due: left,
        learning: 1,
        learned: 0,
        nextDue: left ? null : '2026-12-02T00:00:00',
        question: left ? question : null,
      }),
    ),
    http.post('/api/v1/review', async ({ request }) => {
      const body = await request.json()
      sent.push(body)
      const correct = body.optionIds[0] === 2
      if (correct) left = 0
      return HttpResponse.json({
        correct,
        correctOptionIds: [2],
        correctTexts: [],
        explanation: 'Six sevens',
        learned: false,
        nextDue: '2026-12-02T00:00:00',
      })
    }),
  )
  renderApp('/review')
  await userEvent.click(await screen.findByRole('radio', { name: /48/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Check' }))
  expect(await screen.findByRole('status')).toHaveTextContent('Incorrect')
  expect(screen.getByText('Six sevens')).toBeInTheDocument()
  expect(screen.getByRole('radio', { name: /42/ }).closest('label')).toHaveClass('correct')
  expect(screen.getByRole('radio', { name: /48/ }).closest('label')).toHaveClass('incorrect')

  await userEvent.click(screen.getByRole('button', { name: 'Next' }))
  // The same question again, not answered yet.
  expect(await screen.findByRole('button', { name: 'Check' })).toBeDisabled()
  await userEvent.click(screen.getByRole('radio', { name: /42/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Check' }))
  expect(await screen.findByRole('status')).toHaveTextContent('comes back on December 2')
  await userEvent.click(screen.getByRole('button', { name: 'Next' }))
  expect(await screen.findByText('All done for today!')).toBeInTheDocument()
  expect(sent).toEqual([
    { questionId: 9, optionIds: [1] },
    { questionId: 9, optionIds: [2] },
  ])
})

test('the dashboard reminds of the questions that wait', async () => {
  server.use(
    http.get('/api/v1/review', () => HttpResponse.json({ due: 3, learning: 4, learned: 0, nextDue: null, question })),
    http.get('/api/v1/categories', () => HttpResponse.json([])),
    http.get('/api/v1/quizzes', () =>
      HttpResponse.json({ items: [], page: 0, size: 12, totalItems: 0, totalPages: 0 }),
    ),
  )
  renderApp('/dashboard')
  expect(await screen.findByText('3 questions to repeat today')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Start' })).toHaveAttribute('href', '/review')
})
