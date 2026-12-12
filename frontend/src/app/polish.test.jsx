import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student, teacher } from '../test/renderApp'

const noPublicSets = { items: [], page: 0, size: 12, totalItems: 0, totalPages: 0 }

beforeEach(() => server.use(http.get('/api/v1/card-sets/catalog', () => HttpResponse.json(noPublicSets))))
afterEach(() => vi.restoreAllMocks())

const card = (id) => ({ id, term: `t${id}`, definition: `d${id}`, known: false })
const set = { id: 5, title: 'Geo', description: '', shared: false, mine: true, ownerName: 'A', cardCount: 2 }

test('a page that could not be loaded says so and loads on the next try', async () => {
  signIn(student)
  let online = false
  server.use(http.get('/api/v1/card-sets', () => (online ? HttpResponse.json([]) : HttpResponse.error())))
  renderApp('/sets')
  const alert = await screen.findByRole('alert')
  expect(alert).toHaveTextContent('could not be loaded')
  online = true
  await userEvent.click(within(alert).getByRole('button', { name: 'Try again' }))
  await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
})

test('the tab is named after the page', async () => {
  signIn(student)
  server.use(
    http.get('/api/v1/card-sets/5', () => HttpResponse.json({ ...set, learnedCount: 0, cards: [card(1), card(2)] })),
    http.get('/api/v1/card-sets', () => HttpResponse.json([])),
  )
  const { router } = renderApp('/sets/5')
  await waitFor(() => expect(document.title).toBe('Geo · !Quiz'))
  await router.navigate('/sets')
  await waitFor(() => expect(document.title).toBe('Cards · !Quiz'))
})

test('leaving a changed card set asks first', async () => {
  signIn(student)
  server.use(http.get('/api/v1/card-sets', () => HttpResponse.json([])))
  const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
  const { router } = renderApp('/sets/new')
  await userEvent.type(await screen.findByLabelText('Title'), 'Mine')
  await userEvent.click(screen.getByRole('link', { name: /← Cards/ }))
  expect(confirm).toHaveBeenCalledOnce()
  expect(router.state.location.pathname).toBe('/sets/new')
  expect(screen.getByLabelText('Title')).toHaveValue('Mine')
  confirm.mockReturnValue(true)
  await userEvent.click(screen.getByRole('link', { name: /← Cards/ }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/sets'))
})

test('an untouched form is left without a question, a saved one too', async () => {
  signIn(student)
  server.use(
    http.get('/api/v1/card-sets', () => HttpResponse.json([])),
    http.post('/api/v1/card-sets', () => HttpResponse.json({ id: 5 })),
    http.get('/api/v1/card-sets/5', () => HttpResponse.json({ ...set, learnedCount: 0, cards: [card(1), card(2)] })),
  )
  const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
  const { router } = renderApp('/sets/new')
  await userEvent.click(await screen.findByRole('link', { name: /← Cards/ }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/sets'))
  await router.navigate('/sets/new')
  await userEvent.type(await screen.findByLabelText('Title'), 'Geo')
  await userEvent.click(screen.getByRole('button', { name: /^Save/ }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/sets/5'))
  expect(confirm).not.toHaveBeenCalled()
})

test('a refused quiz names the questions to correct', async () => {
  signIn(teacher)
  const q = { type: 'OPEN', text: 'Why?', explanation: '', timeLimitSeconds: 60, correctIndex: null, options: [] }
  server.use(
    http.get('/api/v1/quizzes/new-form', () =>
      HttpResponse.json({ title: 'T', description: '', categoryId: null, publicQuiz: true, questions: [q, q, q] }),
    ),
    http.get('/api/v1/categories', () => HttpResponse.json([])),
    http.post('/api/v1/quizzes', () =>
      HttpResponse.json(
        {
          status: 400,
          code: 'error.validation',
          args: [],
          fieldErrors: [
            { field: 'questions[2].text', code: 'validation.question.text', args: [] },
            { field: 'questions[0].text', code: 'validation.question.text', args: [] },
          ],
        },
        { status: 400 },
      ),
    ),
  )
  renderApp('/quizzes/new')
  await userEvent.click(await screen.findByRole('button', { name: 'Publish' }))
  expect(await screen.findByText('Correct the questions: 1, 3')).toBeInTheDocument()
  expect(screen.getAllByLabelText('Question text')[0]).toHaveFocus()
})
