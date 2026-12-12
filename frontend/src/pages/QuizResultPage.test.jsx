import { screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student } from '../test/renderApp'

const result = {
  attemptId: 70,
  quizId: 4,
  quizTitle: 'Algebra',
  categoryCode: 'math',
  categoryName: 'Math',
  scorePercent: 75,
  correctCount: 3,
  incorrectCount: 1,
  timeSpentSeconds: 75,
  live: false,
  items: [
    {
      number: 1,
      type: 'SINGLE_CHOICE',
      questionText: '2 + 2 = ?',
      imageUrl: null,
      correct: true,
      selectedAnswers: [{ id: 2, letter: 'B', text: '4' }],
      correctAnswers: [{ id: 2, letter: 'B', text: '4' }],
    },
    {
      number: 2,
      type: 'TRUE_FALSE',
      questionText: 'The sky is green',
      explanation: 'Air scatters blue light.',
      imageUrl: null,
      correct: false,
      selectedAnswers: [{ id: 5, letter: 'A', text: 'True' }],
      correctAnswers: [{ id: 6, letter: 'B', text: 'False' }],
    },
    {
      number: 3,
      type: 'SINGLE_CHOICE',
      questionText: 'Slow one',
      imageUrl: null,
      correct: false,
      selectedAnswers: [],
      correctAnswers: [{ id: 9, letter: 'C', text: 'Paris' }],
    },
  ],
}

test('the result shows score, time and a review of every answer', async () => {
  signIn(student)
  server.use(http.get('/api/v1/attempts/70', () => HttpResponse.json(result)))
  renderApp('/attempts/70')
  expect(await screen.findByText('75%')).toBeInTheDocument()
  expect(screen.getByText('1:15')).toBeInTheDocument()
  expect(screen.getByText('2 + 2 = ?')).toBeInTheDocument()
  expect(screen.getByText('True')).toBeInTheDocument()
  expect(screen.getByText('False')).toBeInTheDocument()
  expect(screen.getByText('C. Paris')).toBeInTheDocument()
  expect(screen.getByText('Air scatters blue light.')).toBeInTheDocument()
  expect(screen.getByText('No answer (time ran out)')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Retry quiz' })).toHaveAttribute('href', '/quizzes/4/take')
})
