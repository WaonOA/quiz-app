import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeAll, expect, test, vi } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, teacher } from '../test/renderApp'

beforeAll(() => {
  URL.createObjectURL = vi.fn(() => 'blob:preview')
  URL.revokeObjectURL = vi.fn()
})

const blankQuestion = () => ({
  id: null,
  type: 'SINGLE_CHOICE',
  text: '',
  timeLimitSeconds: 30,
  correctIndex: 0,
  imageUrl: null,
  removeImage: false,
  options: [0, 1, 2, 3].map(() => ({ id: null, text: '', correct: false })),
})

function newQuiz() {
  signIn(teacher)
  server.use(
    http.get('/api/v1/categories', () => HttpResponse.json([{ id: 3, code: 'math', name: 'Math' }])),
    http.get('/api/v1/quizzes/new-form', () =>
      HttpResponse.json({
        title: '',
        description: '',
        categoryId: null,
        publicQuiz: true,
        questions: [blankQuestion()],
      }),
    ),
  )
}

const blocks = () => Array.from(document.querySelectorAll('.question-block'))

async function fillValidQuiz() {
  await userEvent.type(await screen.findByLabelText('Title'), 'Fractions')
  await userEvent.selectOptions(screen.getByLabelText('Category'), '3')
  await userEvent.click(screen.getByRole('button', { name: '+ Add question' }))
  for (const block of blocks()) {
    await userEvent.type(within(block).getByLabelText('Question text'), 'What is 1/2 + 1/2?')
    for (const input of within(block).getAllByPlaceholderText('Answer')) await userEvent.type(input, 'x')
  }
}

test('a nested validation error is shown under its answer and the input stays', async () => {
  newQuiz()
  server.use(
    http.post('/api/v1/quizzes', () =>
      HttpResponse.json(
        {
          status: 400,
          code: 'validation.form.fixFields',
          args: [],
          fieldErrors: [{ field: 'questions[1].options[0].text', code: 'validation.answerText.required', args: [] }],
        },
        { status: 400 },
      ),
    ),
  )
  renderApp('/quizzes/new')
  await fillValidQuiz()
  await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))
  expect(await screen.findByText('Please fix the highlighted fields.')).toBeInTheDocument()
  const firstAnswer = within(blocks()[1]).getAllByPlaceholderText('Answer')[0]
  expect(firstAnswer).toHaveClass('is-invalid')
  expect(within(blocks()[1]).getByText('Enter the answer text.')).toBeInTheDocument()
  expect(within(blocks()[0]).queryByText('Enter the answer text.')).not.toBeInTheDocument()
  expect(screen.getByLabelText('Title')).toHaveValue('Fractions')
})

test('publish sends the quiz as multipart with the image of the second question as image-1', async () => {
  newQuiz()
  let publish = null
  let quiz = null
  let imageNames = []
  server.use(
    http.post('/api/v1/quizzes', async ({ request }) => {
      publish = new URL(request.url).searchParams.get('publish')
      const data = await request.formData()
      quiz = JSON.parse(await data.get('quiz').text())
      imageNames = [...data.keys()].filter((k) => k.startsWith('image-'))
      return HttpResponse.json({ id: 11, joinCode: '555555', status: 'PUBLISHED' })
    }),
    http.get('/api/v1/quizzes/mine', () => HttpResponse.json([])),
    http.get('/api/v1/quizzes', () =>
      HttpResponse.json({ items: [], page: 0, size: 12, totalItems: 0, totalPages: 0 }),
    ),
  )
  const { router } = renderApp('/quizzes/new')
  await fillValidQuiz()
  const picture = new File(['png'], 'pic.png', { type: 'image/png' })
  await userEvent.upload(within(blocks()[1]).getByLabelText('Image (optional)'), picture)
  await userEvent.click(screen.getByRole('button', { name: 'Publish' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/dashboard'))
  expect(publish).toBe('true')
  expect(quiz.title).toBe('Fractions')
  expect(quiz.categoryId).toBe(3)
  expect(quiz.questions).toHaveLength(2)
  expect(quiz.questions[0].options[0].correct).toBe(true)
  expect(imageNames).toEqual(['image-1'])
  expect(await screen.findByText(/Quiz published\./)).toBeInTheDocument()
})

test('an image of the wrong type is refused before upload', async () => {
  newQuiz()
  renderApp('/quizzes/new')
  await screen.findByLabelText('Title')
  const text = new File(['hi'], 'notes.txt', { type: 'text/plain' })
  await userEvent.upload(within(blocks()[0]).getByLabelText('Image (optional)'), text, { applyAccept: false })
  expect(within(blocks()[0]).getByText(/PNG, JPEG, WEBP or GIF/, { selector: '.field-error' })).toBeInTheDocument()
})

test('editing loads the quiz, shows its code and saves with PUT', async () => {
  signIn(teacher)
  let method = ''
  server.use(
    http.get('/api/v1/categories', () => HttpResponse.json([{ id: 3, code: 'math', name: 'Math' }])),
    http.get('/api/v1/quizzes/5/edit', () =>
      HttpResponse.json({
        quiz: {
          id: 5,
          title: 'Old',
          description: '',
          categoryCode: 'math',
          categoryName: 'Math',
          authorName: 'A',
          questionCount: 1,
          durationSeconds: 30,
          status: 'DRAFT',
          publicQuiz: true,
          joinCode: '424242',
        },
        form: {
          title: 'Old',
          description: '',
          categoryId: 3,
          publicQuiz: true,
          questions: [
            {
              ...blankQuestion(),
              id: 8,
              text: 'Q',
              type: 'TRUE_FALSE',
              options: [
                { id: 1, text: 'True', correct: true },
                { id: 2, text: 'False', correct: false },
              ],
            },
          ],
        },
      }),
    ),
    http.put('/api/v1/quizzes/5', ({ request }) => {
      method = request.method
      return HttpResponse.json({ id: 5, joinCode: '424242', status: 'DRAFT' })
    }),
    http.get('/api/v1/quizzes/mine', () => HttpResponse.json([])),
    http.get('/api/v1/quizzes', () =>
      HttpResponse.json({ items: [], page: 0, size: 12, totalItems: 0, totalPages: 0 }),
    ),
  )
  renderApp('/quizzes/5/edit')
  expect(await screen.findByText('424242')).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Edit quiz' })).toBeInTheDocument()
  expect(screen.getByLabelText('Title')).toHaveValue('Old')
  expect(
    within(blocks()[0])
      .getAllByPlaceholderText('Answer')
      .map((i) => i.value),
  ).toEqual(['True', 'False'])
  await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))
  await waitFor(() => expect(method).toBe('PUT'))
})

test('a refused Start live shows its translated error in the builder', async () => {
  signIn(teacher)
  server.use(
    http.get('/api/v1/categories', () => HttpResponse.json([{ id: 3, code: 'math', name: 'Math' }])),
    http.get('/api/v1/quizzes/6/edit', () =>
      HttpResponse.json({
        quiz: { id: 6, title: 'Live one', status: 'PUBLISHED', publicQuiz: true, joinCode: '515151' },
        form: { title: 'Live one', description: '', categoryId: 3, publicQuiz: true, questions: [blankQuestion()] },
      }),
    ),
    http.post('/api/v1/live', () =>
      HttpResponse.json({ status: 409, code: 'live.error.ended', args: [], fieldErrors: [] }, { status: 409 }),
    ),
  )
  renderApp('/quizzes/6/edit')
  await userEvent.click(await screen.findByRole('button', { name: /Start live/ }))
  expect(await screen.findByRole('alert')).toHaveTextContent('This live session has already ended.')
})

test('coming back to the tab does not reload the quiz over unsaved edits', async () => {
  const { focusManager } = await import('@tanstack/react-query')
  signIn(teacher)
  let loads = 0
  server.use(
    http.get('/api/v1/categories', () => HttpResponse.json([{ id: 3, code: 'math', name: 'Math' }])),
    http.get('/api/v1/quizzes/7/edit', () => {
      loads++
      if (loads > 1)
        return HttpResponse.json(
          { status: 404, code: 'error.quiz.notFound', args: [], fieldErrors: [] },
          { status: 404 },
        )
      return HttpResponse.json({
        quiz: { id: 7, title: 'Mine', status: 'DRAFT', publicQuiz: true, joinCode: '616161' },
        form: { title: 'Mine', description: '', categoryId: 3, publicQuiz: true, questions: [blankQuestion()] },
      })
    }),
  )
  renderApp('/quizzes/7/edit')
  await userEvent.type(await screen.findByLabelText('Title'), ' edited')
  focusManager.setFocused(false)
  focusManager.setFocused(true)
  await new Promise((r) => setTimeout(r, 100))
  expect(screen.getByLabelText('Title')).toHaveValue('Mine edited')
  expect(loads).toBe(1)
  focusManager.setFocused(undefined)
})

test('removing an answer drops its error instead of moving it under the next answer', async () => {
  newQuiz()
  server.use(
    http.post('/api/v1/quizzes', () =>
      HttpResponse.json(
        {
          status: 400,
          code: 'validation.form.fixFields',
          args: [],
          fieldErrors: [{ field: 'questions[1].options[0].text', code: 'validation.answerText.required', args: [] }],
        },
        { status: 400 },
      ),
    ),
  )
  renderApp('/quizzes/new')
  await fillValidQuiz()
  await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))
  expect(await within(blocks()[1]).findByText('Enter the answer text.')).toBeInTheDocument()
  await userEvent.click(within(blocks()[1]).getAllByRole('button', { name: 'Remove answer' })[0])
  expect(within(blocks()[1]).queryByText('Enter the answer text.')).not.toBeInTheDocument()
  expect(within(blocks()[1]).getAllByPlaceholderText('Answer')[0]).not.toHaveClass('is-invalid')
})

test('shuffling and an attempt limit are sent with the quiz', async () => {
  newQuiz()
  let quiz = null
  server.use(
    http.post('/api/v1/quizzes', async ({ request }) => {
      quiz = JSON.parse(await (await request.formData()).get('quiz').text())
      return HttpResponse.json({ id: 11, joinCode: '555555', status: 'DRAFT' })
    }),
  )
  renderApp('/quizzes/new')
  await fillValidQuiz()
  await userEvent.click(screen.getByLabelText('Shuffle questions and answers'))
  await userEvent.type(screen.getByLabelText('Attempts per student'), '3')
  await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))
  await waitFor(() => expect(quiz).not.toBeNull())
  expect(quiz.shuffleQuestions).toBe(true)
  expect(quiz.maxAttempts).toBe(3)
})

test('an explanation is sent with its question', async () => {
  newQuiz()
  let quiz = null
  server.use(
    http.post('/api/v1/quizzes', async ({ request }) => {
      quiz = JSON.parse(await (await request.formData()).get('quiz').text())
      return HttpResponse.json({ id: 11, joinCode: '555555', status: 'DRAFT' })
    }),
  )
  renderApp('/quizzes/new')
  await fillValidQuiz()
  await userEvent.type(within(blocks()[0]).getByLabelText('Explanation (optional)'), 'Two halves')
  await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))
  await waitFor(() => expect(quiz).not.toBeNull())
  expect(quiz.questions.map((q) => q.explanation)).toEqual(['Two halves', ''])
})

test('a matching question is sent with both sides of its pairs and no correct marks', async () => {
  newQuiz()
  let quiz = null
  server.use(
    http.post('/api/v1/quizzes', async ({ request }) => {
      quiz = JSON.parse(await (await request.formData()).get('quiz').text())
      return HttpResponse.json({ id: 11, joinCode: '555555', status: 'DRAFT' })
    }),
  )
  renderApp('/quizzes/new')
  await fillValidQuiz()
  const block = within(blocks()[0])
  await userEvent.selectOptions(block.getByLabelText('Question type'), 'MATCHING')
  expect(block.queryByRole('radio')).not.toBeInTheDocument()
  const pairs = block.getAllByPlaceholderText('Its pair')
  for (const [i, input] of pairs.entries()) await userEvent.type(input, `p${i}`)
  await userEvent.selectOptions(within(blocks()[1]).getByLabelText('Question type'), 'OPEN')
  expect(within(blocks()[1]).queryByPlaceholderText('Answer')).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))
  await waitFor(() => expect(quiz).not.toBeNull())
  expect(quiz.questions[0]).toMatchObject({ type: 'MATCHING', correctIndex: null })
  expect(quiz.questions[0].options.map((o) => o.matchText)).toEqual(pairs.map((_, i) => `p${i}`))
  expect(quiz.questions[1]).toMatchObject({ type: 'OPEN', options: [] })
})

test('questions come from the bank and from pasted cells', async () => {
  newQuiz()
  let quiz = null
  const options = ['x', 'y'].map((text, j) => ({ id: null, text, matchText: null, correct: j === 1 }))
  const question = { id: null, sourceId: 90, type: 'SINGLE_CHOICE', text: 'From the bank', timeLimitSeconds: 20 }
  server.use(
    http.get('/api/v1/questions', () =>
      HttpResponse.json([
        {
          id: 90,
          quizTitle: 'Old quiz',
          authorName: 'Someone',
          own: false,
          question: { ...question, correctIndex: 1, imageUrl: null, options },
        },
      ]),
    ),
    http.post('/api/v1/quizzes', async ({ request }) => {
      quiz = JSON.parse(await (await request.formData()).get('quiz').text())
      return HttpResponse.json({ id: 11, joinCode: '555555', status: 'DRAFT' })
    }),
  )
  renderApp('/quizzes/new')
  await fillValidQuiz()
  const before = blocks().length
  await userEvent.click(screen.getByText('From the question bank'))
  await userEvent.click(await screen.findByRole('button', { name: 'Add' }))
  await userEvent.click(screen.getByText('From a table'))
  await userEvent.click(screen.getByLabelText('Cells from a table'))
  await userEvent.paste('Question\tType\t1\t2\t3\t4\t5\t6\tCorrect\n2+2\t\t3\t4\t\t\t\t\t2')
  await userEvent.click(screen.getByRole('button', { name: 'Add questions' }))
  expect(blocks()).toHaveLength(before + 2)
  await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))
  await waitFor(() => expect(quiz).not.toBeNull())
  expect(quiz.questions.at(-2)).toMatchObject({ id: null, sourceId: 90, text: 'From the bank', correctIndex: 1 })
  expect(quiz.questions.at(-1)).toMatchObject({ text: '2+2', correctIndex: 1, sourceId: null })
})
