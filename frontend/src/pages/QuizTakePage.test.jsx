import { act, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student } from '../test/renderApp'

const question = (over = {}) => ({
  attemptId: 70,
  quizId: 4,
  quizTitle: 'Algebra',
  questionId: 100,
  number: 1,
  total: 5,
  type: 'SINGLE_CHOICE',
  text: '2 + 2 = ?',
  imageUrl: null,
  timeLimitSeconds: 30,
  remainingSeconds: 30,
  options: [
    { id: 1, letter: 'A', text: '3' },
    { id: 2, letter: 'B', text: '4' },
    { id: 3, letter: 'C', text: '5' },
  ],
  ...over,
})

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  signIn(student)
  // The result page opened at the end of a quiz is tested on its own.
  server.use(
    http.get('/api/v1/attempts/:id', () =>
      HttpResponse.json({ status: 404, code: 'x', args: [], fieldErrors: [] }, { status: 404 }),
    ),
  )
})
afterEach(() => vi.useRealTimers())

const user = () => userEvent.setup({ advanceTimers: vi.advanceTimersByTime })

test('Next stays off until an answer is picked; key 2 picks the second answer', async () => {
  server.use(
    http.get('/api/v1/quizzes/4/take', () => HttpResponse.json({ question: question(), finishedAttemptId: null })),
  )
  renderApp('/quizzes/4/take')
  expect(await screen.findByText('Question 1 of 5')).toBeInTheDocument()
  const next = screen.getByRole('button', { name: 'Next' })
  expect(next).toBeDisabled()
  await user().keyboard('2')
  expect(screen.getByRole('radio', { name: /4/ })).toBeChecked()
  expect(screen.getByText('✓ Answer selected')).toBeInTheDocument()
  expect(next).toBeEnabled()
})

test('when time runs out one empty answer is sent and the next question opens', async () => {
  let posts = []
  let current = question({ remainingSeconds: 3 })
  server.use(
    http.get('/api/v1/quizzes/4/take', () => HttpResponse.json({ question: current, finishedAttemptId: null })),
    http.post('/api/v1/quizzes/4/take', async ({ request }) => {
      posts = [...posts, await request.json()]
      current = question({ questionId: 101, number: 2, text: 'Next one' })
      return HttpResponse.json({ attemptId: 70, quizId: 4, finished: false })
    }),
  )
  renderApp('/quizzes/4/take')
  await screen.findByText('2 + 2 = ?')
  await user().click(screen.getByRole('radio', { name: /4/ }))
  await act(() => vi.advanceTimersByTimeAsync(3500))
  expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled()
  expect(await screen.findByText('Next one')).toBeInTheDocument()
  expect(posts).toEqual([{ attemptId: 70, questionId: 100, optionIds: [] }])
})

test('a double submit sends one answer', async () => {
  let count = 0
  server.use(
    http.get('/api/v1/quizzes/4/take', () => HttpResponse.json({ question: question(), finishedAttemptId: null })),
    http.post('/api/v1/quizzes/4/take', async () => {
      count++
      await new Promise((r) => setTimeout(r, 50))
      return HttpResponse.json({ attemptId: 70, quizId: 4, finished: true })
    }),
  )
  const { router } = renderApp('/quizzes/4/take')
  await screen.findByText('2 + 2 = ?')
  const u = user()
  await u.click(screen.getByRole('radio', { name: /4/ }))
  const next = screen.getByRole('button', { name: 'Next' })
  await u.click(next)
  await u.click(next)
  await waitFor(() => expect(router.state.location.pathname).toBe('/attempts/70'))
  expect(count).toBe(1)
})

test('the last answer opens the result', async () => {
  let sent
  server.use(
    http.get('/api/v1/quizzes/4/take', () =>
      HttpResponse.json({ question: question({ number: 5, type: 'MULTIPLE_CHOICE' }), finishedAttemptId: null }),
    ),
    http.post('/api/v1/quizzes/4/take', async ({ request }) => {
      sent = await request.json()
      return HttpResponse.json({ attemptId: 70, quizId: 4, finished: true })
    }),
  )
  const { router } = renderApp('/quizzes/4/take')
  await screen.findByText('Select all that apply')
  const u = user()
  await u.keyboard('ac')
  expect(screen.getByText('✓ 2 answers selected')).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Finish' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/attempts/70'))
  expect(sent).toEqual({ attemptId: 70, questionId: 100, optionIds: [1, 3] })
})

test('reopening continues from the question the server keeps; the join code is passed on', async () => {
  let code = null
  server.use(
    http.get('/api/v1/quizzes/4/take', ({ request }) => {
      code = new URL(request.url).searchParams.get('code')
      return HttpResponse.json({ question: question({ number: 3, remainingSeconds: 12 }), finishedAttemptId: null })
    }),
  )
  renderApp('/quizzes/4/take?code=123456')
  expect(await screen.findByText('Question 3 of 5')).toBeInTheDocument()
  expect(screen.getByText('0:12')).toBeInTheDocument()
  expect(code).toBe('123456')
})

test('an already finished attempt opens its result', async () => {
  server.use(http.get('/api/v1/quizzes/4/take', () => HttpResponse.json({ question: null, finishedAttemptId: 66 })))
  const { router } = renderApp('/quizzes/4/take')
  await waitFor(() => expect(router.state.location.pathname).toBe('/attempts/66'))
})

test('a private quiz shows the reason', async () => {
  server.use(
    http.get('/api/v1/quizzes/4/take', () =>
      HttpResponse.json({ status: 403, code: 'error.quiz.private', args: [], fieldErrors: [] }, { status: 403 }),
    ),
  )
  renderApp('/quizzes/4/take')
  expect(await screen.findByText('This quiz is private. Use its join code from the Dashboard.')).toBeInTheDocument()
})

function setVisibility(state) {
  Object.defineProperty(document, 'visibilityState', { configurable: true, get: () => state })
  act(() => {
    document.dispatchEvent(new Event('visibilitychange'))
  })
}

test('leaving the page during the quiz is reported once per leave, and the student is told so', async () => {
  let leaves = 0
  server.use(
    http.get('/api/v1/quizzes/4/take', () => HttpResponse.json({ question: question(), finishedAttemptId: null })),
    http.post('/api/v1/attempts/70/left', () => HttpResponse.json({ leftPageCount: ++leaves })),
  )
  renderApp('/quizzes/4/take')
  expect(await screen.findByText('Your teacher sees if you leave this page during the quiz.')).toBeInTheDocument()
  try {
    setVisibility('hidden')
    setVisibility('visible')
    expect(await screen.findByText('You left the page (1 so far). Your teacher will see this.')).toBeInTheDocument()
    setVisibility('hidden')
    setVisibility('visible')
    expect(await screen.findByText('You left the page (2 so far). Your teacher will see this.')).toBeInTheDocument()
    expect(leaves).toBe(2)
  } finally {
    setVisibility('visible')
  }
})

test('exit asks first, then leaves the attempt', async () => {
  let exited = false
  vi.spyOn(window, 'confirm').mockReturnValue(true)
  server.use(
    http.get('/api/v1/quizzes/4/take', () => HttpResponse.json({ question: question(), finishedAttemptId: null })),
    http.post('/api/v1/attempts/70/exit', () => {
      exited = true
      return new HttpResponse(null, { status: 204 })
    }),
    http.get('/api/v1/categories', () => HttpResponse.json([])),
    http.get('/api/v1/quizzes', () =>
      HttpResponse.json({ items: [], page: 0, size: 12, totalItems: 0, totalPages: 0 }),
    ),
  )
  const { router } = renderApp('/quizzes/4/take')
  await user().click(await screen.findByRole('button', { name: 'Exit quiz' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/dashboard'))
  expect(exited).toBe(true)
  expect(window.confirm).toHaveBeenCalledWith('Exit the quiz? This attempt will not be completed.')
})

test('if sending the empty answer fails after time runs out, Next sends it again', async () => {
  let posts = 0
  let current = question({ remainingSeconds: 2 })
  server.use(
    http.get('/api/v1/quizzes/4/take', () => HttpResponse.json({ question: current, finishedAttemptId: null })),
    http.post('/api/v1/quizzes/4/take', () => {
      posts++
      if (posts === 1) return new HttpResponse('Bad Gateway', { status: 502 })
      current = question({ questionId: 101, number: 2, text: 'Next one' })
      return HttpResponse.json({ attemptId: 70, quizId: 4, finished: false })
    }),
  )
  renderApp('/quizzes/4/take')
  await screen.findByText('2 + 2 = ?')
  await act(() => vi.advanceTimersByTimeAsync(2500))
  const next = await screen.findByRole('button', { name: 'Next' })
  await waitFor(() => expect(next).toBeEnabled())
  await user().click(next)
  expect(await screen.findByText('Next one')).toBeInTheDocument()
  expect(posts).toBe(2)
})

test('exit still leaves for the dashboard when the server refuses it, with no unhandled error', async () => {
  vi.spyOn(window, 'confirm').mockReturnValue(true)
  server.use(
    http.get('/api/v1/quizzes/4/take', () => HttpResponse.json({ question: question(), finishedAttemptId: null })),
    http.post('/api/v1/attempts/70/exit', () => new HttpResponse('Bad Gateway', { status: 502 })),
    http.get('/api/v1/categories', () => HttpResponse.json([])),
    http.get('/api/v1/quizzes', () =>
      HttpResponse.json({ items: [], page: 0, size: 12, totalItems: 0, totalPages: 0 }),
    ),
  )
  const { router } = renderApp('/quizzes/4/take')
  await user().click(await screen.findByRole('button', { name: 'Exit quiz' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/dashboard'))
})

/** Serves one question and returns the list of answers the page sends. */
function serveOne(over) {
  const posts = []
  server.use(
    http.get('/api/v1/quizzes/4/take', () => HttpResponse.json({ question: question(over), finishedAttemptId: null })),
    http.post('/api/v1/quizzes/4/take', async ({ request }) => {
      posts.push(await request.json())
      return HttpResponse.json({ attemptId: 70, quizId: 4, finished: true })
    }),
  )
  renderApp('/quizzes/4/take')
  return posts
}

test('a typed answer is sent as text; digits in it do not pick options', async () => {
  const posts = serveOne({ type: 'FILL_BLANK', options: [], matches: [] })
  const next = await screen.findByRole('button', { name: 'Next' })
  expect(next).toBeDisabled()
  await user().type(screen.getByRole('textbox', { name: 'Your answer' }), 'about 42')
  await user().click(next)
  await waitFor(() => expect(posts).toEqual([{ attemptId: 70, questionId: 100, texts: ['about 42'] }]))
})

test('items are put in order with the arrows', async () => {
  const posts = serveOne({ type: 'ORDERING', matches: [] })
  await user().click(await screen.findByRole('button', { name: 'Move up: 5' }))
  await user().click(screen.getByRole('button', { name: 'Next' }))
  await waitFor(() => expect(posts[0]?.texts).toEqual(['3', '5', '4']))
})

test('pairs: a counterpart taken twice leaves the first item', async () => {
  const posts = serveOne({
    type: 'MATCHING',
    options: [
      { id: 1, letter: 'A', text: 'cat' },
      { id: 2, letter: 'B', text: 'dog' },
    ],
    matches: ['woof', 'meow'],
  })
  const cat = await screen.findByRole('combobox', { name: /cat/ })
  const dog = screen.getByRole('combobox', { name: /dog/ })
  await user().selectOptions(cat, 'woof')
  await user().selectOptions(dog, 'woof')
  expect(cat).toHaveValue('')
  expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled()
  await user().selectOptions(cat, 'meow')
  await user().click(screen.getByRole('button', { name: 'Next' }))
  await waitFor(() => expect(posts[0]?.texts).toEqual(['meow', 'woof']))
})
