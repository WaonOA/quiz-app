import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student, teacher } from '../test/renderApp'

const quiz = (over = {}) => ({
  id: 4,
  title: 'Algebra basics',
  description: 'Equations',
  categoryCode: 'math',
  categoryName: 'Math',
  authorName: 'Aru Teacher',
  questionCount: 5,
  durationSeconds: 150,
  status: 'PUBLISHED',
  publicQuiz: true,
  joinCode: '111111',
  flashcards: false,
  ...over,
})
const set = (over = {}) => ({
  id: 3,
  title: 'Algebra terms',
  description: '',
  ownerName: 'Aru Teacher',
  mine: true,
  shared: true,
  cardCount: 10,
  learnedCount: 2,
  cards: null,
  ...over,
})
const found = (over = {}) => ({
  quizzes: [quiz(), quiz({ id: 5, title: 'Algebra quiz of someone', authorName: 'Bek' })],
  myQuizIds: [4],
  cardSets: [set()],
  classes: [{ id: 2, name: 'Algebra 10A', teacherName: 'Aru Teacher', joinCode: '222222', studentCount: 3 }],
  ...over,
})

test('a teacher finds own and open quizzes, card sets and classes; the words go into the address', async () => {
  signIn(teacher)
  const asked = []
  server.use(
    http.get('/api/v1/search', ({ request }) => {
      asked.push(new URL(request.url).searchParams.get('q'))
      return HttpResponse.json(found())
    }),
  )
  const { router } = renderApp('/search')
  const field = await screen.findByRole('searchbox', { name: 'Search quizzes, card sets and classes' })
  expect(screen.getByText('Type at least two letters.')).toBeInTheDocument()
  await userEvent.type(field, 'alg')

  const quizzes = await screen.findByRole('region', { name: 'Quizzes' })
  const own = within(quizzes).getByText('Algebra basics').closest('article')
  expect(within(own).getByRole('link', { name: 'Edit' })).toHaveAttribute('href', '/quizzes/4/edit')
  const other = within(quizzes).getByText('Algebra quiz of someone').closest('article')
  expect(within(other).queryByRole('link', { name: 'Edit' })).not.toBeInTheDocument()
  expect(within(other).getByRole('link', { name: 'Bek' })).toBeInTheDocument()
  const sets = screen.getByRole('region', { name: 'Card sets' })
  expect(within(sets).getByRole('link', { name: /Algebra terms/ })).toHaveAttribute('href', '/sets/3')
  const classes = screen.getByRole('region', { name: 'Classes' })
  expect(within(classes).getByRole('link', { name: /Algebra 10A/ })).toHaveAttribute('href', '/classes/2')
  expect(router.state.location.search).toBe('?q=alg')
  expect(asked.at(-1)).toBe('alg')
  expect(asked).not.toContain('a')
})

test('a student starts an open quiz from the results; a class has no page of its own', async () => {
  signIn(student)
  server.use(
    http.get('/api/v1/search', () =>
      HttpResponse.json(found({ myQuizIds: [], quizzes: [quiz({ flashcards: true })] })),
    ),
  )
  renderApp('/search?q=alg')
  const quizzes = await screen.findByRole('region', { name: 'Quizzes' })
  expect(within(quizzes).getByRole('link', { name: 'Start' })).toHaveAttribute('href', '/quizzes/4/take')
  const classes = screen.getByRole('region', { name: 'Classes' })
  expect(within(classes).getByText('Algebra 10A')).toBeInTheDocument()
  expect(within(classes).getByRole('link', { name: /Algebra 10A/ })).toHaveAttribute('href', '/classes')
})

test('nothing found says so and shows no empty sections', async () => {
  signIn(student)
  server.use(
    http.get('/api/v1/search', () => HttpResponse.json({ quizzes: [], myQuizIds: [], cardSets: [], classes: [] })),
  )
  renderApp('/search?q=zzz')
  expect(await screen.findByText('Nothing found for “zzz”.')).toBeInTheDocument()
  expect(screen.queryByRole('region', { name: 'Quizzes' })).not.toBeInTheDocument()
})

test('the main menu has Search', async () => {
  signIn(student)
  renderApp('/dashboard')
  expect(await screen.findByRole('link', { name: 'Search' })).toHaveAttribute('href', '/search')
})
