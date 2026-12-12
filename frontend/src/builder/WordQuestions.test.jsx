import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student, teacher } from '../test/renderApp'

const question = (over) => ({
  type: 'SINGLE_CHOICE',
  explanation: '',
  timeLimitSeconds: 30,
  correctIndex: 1,
  fromCard: false,
  options: [
    { text: 'Rome', correct: false },
    { text: 'Paris', correct: false },
  ],
  ...over,
})
const found = {
  questions: [
    question({ text: 'Capital of France?' }),
    question({ text: 'Unclear?', correctIndex: null }),
    question({ text: 'turns code into a program', fromCard: true }),
  ],
  cards: [
    { term: 'Compiler', definition: 'turns code into a program' },
    { term: 'Paris', definition: 'Capital of France?' },
  ],
}

beforeEach(() => {
  server.use(
    http.post('/api/v1/import/word', () => HttpResponse.json(found)),
    http.get('/api/v1/quizzes/new-form', () =>
      // The server puts an empty question into a new quiz.
      HttpResponse.json({
        title: null,
        description: null,
        categoryId: null,
        publicQuiz: true,
        questions: [question({ id: null, text: null, correctIndex: null, options: [] })],
      }),
    ),
    http.get('/api/v1/categories', () => HttpResponse.json([])),
  )
})

const choose = async (name) =>
  userEvent.upload(await screen.findByLabelText(/Choose a Word file/), new File(['x'], name))
const texts = () => screen.getAllByLabelText('Question text').map((e) => e.value)

test('questions from a Word file go into the editor and can be corrected there', async () => {
  signIn(teacher)
  renderApp('/quizzes/new')
  await choose('Geo.docx')
  expect(await screen.findByDisplayValue('Geo')).toBeInTheDocument()
  expect(texts()).toEqual(['Capital of France?', 'Unclear?'])
  expect(screen.getByText('Mark the right answer in questions: 2.')).toBeInTheDocument()

  const first = screen.getAllByLabelText('Question text')[0]
  await userEvent.clear(first)
  await userEvent.type(first, 'Corrected?')
  await userEvent.click(screen.getByRole('button', { name: /made from definitions · 1/ }))
  // What was corrected stays when more questions are added.
  expect(texts()).toEqual(['Corrected?', 'Unclear?', 'Which term is this: turns code into a program?'])
  expect(screen.queryByRole('button', { name: /made from definitions/ })).not.toBeInTheDocument()
})

test('the cards of the file are saved as a set without leaving the quiz', async () => {
  let saved
  server.use(
    http.post('/api/v1/card-sets', async ({ request }) => {
      saved = await request.json()
      return HttpResponse.json({ id: 9 })
    }),
  )
  signIn(teacher)
  renderApp('/quizzes/new')
  await choose('Geo.docx')
  await userEvent.click(await screen.findByRole('button', { name: /card set · 2/ }))
  expect(await screen.findByRole('link', { name: 'Open the set' })).toHaveAttribute('href', '/sets/9')
  expect(saved.title).toBe('Geo')
  expect(saved.cards).toHaveLength(2)
  expect(texts()).toHaveLength(2)
})

test('cards from a Word file go into a new set', async () => {
  signIn(student)
  renderApp('/sets/new')
  await choose('Geo.docx')
  await waitFor(() => expect(screen.getByLabelText('Title')).toHaveValue('Geo'))
  expect(screen.getByLabelText('Term 1')).toHaveValue('Compiler')
  expect(screen.queryByLabelText('Term 3')).not.toBeInTheDocument()
})

test('the reason is shown when the file cannot be read', async () => {
  server.use(
    http.post('/api/v1/import/word', () =>
      HttpResponse.json({ status: 400, code: 'validation.word.old', args: [], fieldErrors: [] }, { status: 400 }),
    ),
  )
  signIn(student)
  renderApp('/sets/new')
  await choose('old.doc')
  expect(await screen.findByRole('alert')).toHaveTextContent('save it as .docx')
})
