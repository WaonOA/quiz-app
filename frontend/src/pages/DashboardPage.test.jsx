import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { expect, test, vi } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student, teacher } from '../test/renderApp'

const card = (over) => ({
  id: 1,
  title: 'Algebra basics',
  description: 'Linear equations',
  categoryCode: 'math',
  categoryName: 'Math',
  authorName: 'Aru Teacher',
  questionCount: 5,
  durationSeconds: 150,
  status: 'PUBLISHED',
  publicQuiz: true,
  joinCode: '123456',
  ...over,
})

function catalog(cards = [card({})], popular = []) {
  let lastCategory = null
  server.use(
    http.get('/api/v1/quizzes/popular', () => HttpResponse.json(popular)),
    http.get('/api/v1/categories', () => HttpResponse.json([{ id: 3, code: 'math', name: 'Math' }])),
    http.get('/api/v1/quizzes', ({ request }) => {
      // Behaves like the server: search on title/description, then pages of `size`.
      const params = new URL(request.url).searchParams
      lastCategory = params.get('categoryId')
      const q = (params.get('q') ?? '').toLowerCase()
      const page = Number(params.get('page') ?? 0)
      const size = Number(params.get('size') ?? 12)
      const found = cards.filter((c) => !q || `${c.title} ${c.description}`.toLowerCase().includes(q))
      return HttpResponse.json({
        items: found.slice(page * size, page * size + size),
        page,
        size,
        totalItems: found.length,
        totalPages: Math.ceil(found.length / size),
      })
    }),
  )
  return () => lastCategory
}

/** The catalog section: the newest quizzes are also shown in their own row above it. */
const inCatalog = async () => within((await screen.findByRole('heading', { name: 'Quiz catalog' })).closest('section'))
const inSection = async (name) => within((await screen.findByRole('heading', { name })).closest('section'))

test('a student sees the catalog and no Create quiz button', async () => {
  signIn(student)
  catalog()
  renderApp('/dashboard')
  const shown = await inCatalog()
  expect(await shown.findByText('Algebra basics')).toBeInTheDocument()
  expect(shown.getByText('5 questions')).toBeInTheDocument()
  expect(shown.getByText('3 min')).toBeInTheDocument()
  expect(screen.queryByText(/Create quiz/)).not.toBeInTheDocument()
  expect(shown.getByRole('link', { name: 'Start' })).toHaveAttribute('href', '/quizzes/1/take')
})

test('picking a category filters the catalog', async () => {
  signIn(student)
  const lastCategory = catalog()
  renderApp('/dashboard')
  const subject = await screen.findByRole('combobox', { name: 'Subject' })
  await screen.findByRole('option', { name: 'Math' })
  await userEvent.selectOptions(subject, 'Math')
  await waitFor(() => expect(lastCategory()).toBe('3'))
})

test('the search box asks the server for matching quizzes', async () => {
  signIn(student)
  catalog([card({}), card({ id: 2, title: 'Java fundamentals', description: 'OOP' })])
  renderApp('/dashboard')
  const shown = await inCatalog()
  expect(await shown.findByText('Java fundamentals')).toBeInTheDocument()
  expect(shown.getByText('2 quizzes available')).toBeInTheDocument()
  await userEvent.type(shown.getByRole('searchbox', { name: 'Search quizzes' }), 'java')
  // The search runs on the server once typing pauses.
  await waitFor(() => expect(shown.queryByText('Algebra basics')).not.toBeInTheDocument())
  expect(shown.getByText('Java fundamentals')).toBeInTheDocument()
  expect(shown.getByText('1 quizzes available')).toBeInTheDocument()
})

test('a wrong join code shows the translated error', async () => {
  signIn(student)
  catalog()
  server.use(
    http.post('/api/v1/quizzes/join', () =>
      HttpResponse.json({ status: 404, code: 'error.quiz.notFound', args: [], fieldErrors: [] }, { status: 404 }),
    ),
  )
  renderApp('/dashboard')
  await userEvent.click(await screen.findByLabelText('Code digit 1'))
  await userEvent.keyboard('999999')
  await userEvent.click(screen.getByRole('button', { name: 'Join' }))
  expect(await screen.findByText('Quiz not found.')).toBeInTheDocument()
})

test('a right join code opens the quiz with the code', async () => {
  signIn(student)
  catalog()
  server.use(http.post('/api/v1/quizzes/join', () => HttpResponse.json({ quizId: 42 })))
  const { router } = renderApp('/dashboard')
  await userEvent.click(await screen.findByLabelText('Code digit 1'))
  await userEvent.keyboard('123456')
  await userEvent.click(screen.getByRole('button', { name: 'Join' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/quizzes/42/take'))
  expect(router.state.location.search).toBe('?code=123456')
})

test('a live PIN opens the player page', async () => {
  signIn(student)
  catalog()
  server.use(http.post('/api/v1/live/join', () => HttpResponse.json({ sessionId: 9 })))
  const { router } = renderApp('/dashboard')
  await userEvent.click(await screen.findByLabelText('PIN digit 1'))
  await userEvent.keyboard('654321')
  await userEvent.click(screen.getByRole('button', { name: 'Join the game' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/live/9/play'))
})

test('a teacher sees own quizzes with status, code and Start live only when published', async () => {
  signIn(teacher)
  catalog([])
  server.use(
    http.get('/api/v1/quizzes/mine', () =>
      HttpResponse.json([
        card({ id: 5, title: 'Draft quiz', status: 'DRAFT', joinCode: '111111' }),
        card({ id: 6, title: 'Ready quiz', joinCode: '222222' }),
      ]),
    ),
    http.post('/api/v1/live', ({ request }) => {
      expect(new URL(request.url).searchParams.get('quizId')).toBe('6')
      return HttpResponse.json({ sessionId: 77 })
    }),
  )
  const { router } = renderApp('/dashboard')
  const draft = (await screen.findByText('Draft quiz')).closest('article')
  expect(screen.getAllByRole('link', { name: /Create quiz/ }).length).toBeGreaterThan(0)
  expect(within(draft).getByText('Draft')).toBeInTheDocument()
  expect(within(draft).getByText('111111')).toBeInTheDocument()
  expect(within(draft).queryByRole('button', { name: /Start live/ })).not.toBeInTheDocument()
  expect(within(draft).getByRole('link', { name: 'Statistics' })).toHaveAttribute('href', '/statistics?quizId=5')
  const ready = screen.getByText('Ready quiz').closest('article')
  await userEvent.click(within(ready).getByRole('button', { name: /Start live/ }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/live/77/host'))
})

test('Copy makes a draft copy of a quiz and opens it in the builder', async () => {
  signIn(teacher)
  catalog([])
  let copied = null
  server.use(
    http.get('/api/v1/quizzes/mine', () => HttpResponse.json([card({ id: 6, title: 'Ready quiz' })])),
    http.post('/api/v1/quizzes/6/copy', () => {
      copied = 6
      return HttpResponse.json({ id: 12, joinCode: '333333', status: 'DRAFT' })
    }),
  )
  const { router } = renderApp('/dashboard')
  const ready = (await screen.findByText('Ready quiz')).closest('article')
  await userEvent.click(within(ready).getByRole('button', { name: 'Copy' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/quizzes/12/edit'))
  expect(copied).toBe(6)
})

test('Delete asks first, removes the quiz and shows why when students already took it', async () => {
  signIn(teacher)
  catalog([])
  let quizzes = [card({ id: 6, title: 'Old quiz' }), card({ id: 8, title: 'Taken quiz' })]
  server.use(
    http.get('/api/v1/quizzes/mine', () => HttpResponse.json(quizzes)),
    http.delete('/api/v1/quizzes/6', () => {
      quizzes = quizzes.filter((q) => q.id !== 6)
      return new HttpResponse(null, { status: 204 })
    }),
    http.delete('/api/v1/quizzes/8', () =>
      HttpResponse.json({ status: 409, code: 'error.quiz.hasAttempts', args: [], fieldErrors: [] }, { status: 409 }),
    ),
  )
  vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValue(true)
  renderApp('/dashboard')
  const old = (await screen.findByText('Old quiz')).closest('article')
  await userEvent.click(within(old).getByRole('button', { name: 'Delete' }))
  expect(screen.getByText('Old quiz')).toBeInTheDocument()
  await userEvent.click(within(old).getByRole('button', { name: 'Delete' }))
  await waitFor(() => expect(screen.queryByText('Old quiz')).not.toBeInTheDocument())
  const taken = screen.getByText('Taken quiz').closest('article')
  await userEvent.click(within(taken).getByRole('button', { name: 'Delete' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Students have already taken this quiz')
})

test('the catalog comes in pages with Next and Previous', async () => {
  signIn(student)
  catalog(Array.from({ length: 13 }, (_, i) => card({ id: i + 1, title: `Quiz ${i + 1}` })))
  renderApp('/dashboard')
  const shown = await inCatalog()
  expect(await shown.findByText('Quiz 1')).toBeInTheDocument()
  expect(shown.getByText('Page 1 of 2')).toBeInTheDocument()
  expect(shown.queryByText('Quiz 13')).not.toBeInTheDocument()
  expect(shown.getByRole('button', { name: 'Previous' })).toBeDisabled()
  await userEvent.click(shown.getByRole('button', { name: 'Next' }))
  expect(await shown.findByText('Quiz 13')).toBeInTheDocument()
  expect(shown.getByText('Page 2 of 2')).toBeInTheDocument()
  expect(shown.getByRole('button', { name: 'Next' })).toBeDisabled()
})

test('the newest and the most popular quizzes have rows of their own', async () => {
  signIn(student)
  const java = card({ id: 2, title: 'Java fundamentals' })
  catalog([java, card({})], [{ quiz: java, plays: 3 }])
  renderApp('/dashboard')
  const latest = await inSection('New quizzes')
  expect(await latest.findByText('Java fundamentals')).toBeInTheDocument()
  expect(latest.getByText('Algebra basics')).toBeInTheDocument()
  const popular = await inSection('Popular quizzes')
  expect(await popular.findByText('Taken 3 times')).toBeInTheDocument()
  expect(popular.queryByText('Algebra basics')).not.toBeInTheDocument()
  expect(popular.getByRole('link', { name: 'Start' })).toHaveAttribute('href', '/quizzes/2/take')
})

test('rows with nothing in them are not shown', async () => {
  signIn(teacher)
  catalog([])
  server.use(http.get('/api/v1/quizzes/mine', () => HttpResponse.json([card({ title: 'Mine' })])))
  renderApp('/dashboard')
  expect(await screen.findByText('Mine')).toBeInTheDocument()
  expect(await screen.findByText('No quizzes here yet')).toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: 'New quizzes' })).not.toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: 'Popular quizzes' })).not.toBeInTheDocument()
})
