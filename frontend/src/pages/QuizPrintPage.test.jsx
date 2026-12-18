import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, expect, test, vi } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, teacher } from '../test/renderApp'

afterEach(() => vi.restoreAllMocks())

const quiz = {
  quiz: { id: 4, title: 'Geo' },
  form: {
    title: 'Geo',
    description: 'Capitals',
    questions: [
      {
        id: 1,
        type: 'SINGLE_CHOICE',
        text: 'Capital of France?',
        imageUrl: '/uploads/map.png',
        options: [
          { text: 'Rome', correct: false },
          { text: 'Paris', correct: true },
        ],
      },
    ],
  },
}

test('a teacher sees the quiz as on paper, hides the key and downloads it for Word', async () => {
  signIn(teacher)
  server.use(http.get('/api/v1/quizzes/4/edit', () => HttpResponse.json(quiz)))
  const saved = []
  vi.spyOn(URL, 'createObjectURL').mockImplementation((blob) => {
    saved.push(blob)
    return 'blob:geo'
  })
  vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
  const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function () {
    saved.push(this.download)
  })
  const print = vi.spyOn(window, 'print').mockImplementation(() => {})
  renderApp('/quizzes/4/print')

  expect(await screen.findByText('1. Capital of France?')).toBeInTheDocument()
  expect(screen.getByText('B) Paris')).toBeInTheDocument()
  expect(screen.getByRole('img')).toHaveAttribute('src', '/uploads/map.png')
  expect(screen.getByText('Answer key: Geo')).toBeInTheDocument()
  await userEvent.click(screen.getByLabelText('Add the answer key'))
  expect(screen.queryByText('Answer key: Geo')).not.toBeInTheDocument()

  await userEvent.click(screen.getByRole('button', { name: 'Print or save as PDF' }))
  expect(print).toHaveBeenCalledOnce()
  await userEvent.click(screen.getByRole('button', { name: 'Download Word' }))
  await waitFor(() => expect(click).toHaveBeenCalledOnce())
  expect(saved[0]).toBeInstanceOf(Blob)
  expect(saved[1]).toBe('Geo.docx')
})

test('the dashboard links every own quiz to its printout', async () => {
  signIn(teacher)
  server.use(
    http.get('/api/v1/quizzes/mine', () => HttpResponse.json([{ ...quiz.quiz, status: 'DRAFT', questionCount: 1 }])),
    http.get('/api/v1/quizzes', () =>
      HttpResponse.json({ items: [], page: 0, size: 12, totalItems: 0, totalPages: 0 }),
    ),
    http.get('/api/v1/quizzes/popular', () => HttpResponse.json([])),
    http.get('/api/v1/categories', () => HttpResponse.json([])),
  )
  renderApp('/dashboard')
  expect(await screen.findByRole('link', { name: 'Print' })).toHaveAttribute('href', '/quizzes/4/print')
})
