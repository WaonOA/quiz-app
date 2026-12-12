import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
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

/** The server puts an empty question into a new quiz. */
const blank = question({ id: null, text: null, correctIndex: null, options: [] })

async function upload(name = 'Geo.docx') {
  let sent
  server.use(
    http.post('/api/v1/import/word', async ({ request }) => {
      sent = [...(await request.formData()).keys()]
      return HttpResponse.json(found)
    }),
    http.get('/api/v1/quizzes/new-form', () =>
      HttpResponse.json({ title: null, description: null, categoryId: null, publicQuiz: true, questions: [blank] }),
    ),
    http.get('/api/v1/categories', () => HttpResponse.json([])),
  )
  const view = renderApp('/import')
  await userEvent.upload(await screen.findByLabelText(/Choose a Word file/), new File(['x'], name))
  return { ...view, sent: () => sent }
}

test('a teacher opens the chosen questions in the quiz editor', async () => {
  signIn(teacher)
  const { sent } = await upload()
  expect(await screen.findByRole('status')).toHaveTextContent('3 questions, 2 cards')
  expect(sent()).toEqual(['file'])
  // The question made from a definition is off, because the file has its own questions.
  const fromCard = screen.getByRole('checkbox', { name: /made from a definition/ })
  expect(fromCard).not.toBeChecked()
  expect(screen.getByText(/Questions without a right answer: 1/)).toBeInTheDocument()
  await userEvent.click(fromCard)
  await userEvent.click(screen.getByRole('checkbox', { name: /Unclear/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Create a quiz · 2' }))
  expect(await screen.findByDisplayValue('Geo')).toBeInTheDocument()
  expect(screen.getByDisplayValue('Capital of France?')).toBeInTheDocument()
  expect(screen.getByDisplayValue('Which term is this: turns code into a program?')).toBeInTheDocument()
  expect(screen.queryByDisplayValue('Unclear?')).not.toBeInTheDocument()
  expect(screen.getAllByLabelText('Question text')).toHaveLength(2)
})

test('a student gets only cards and opens them as a new set', async () => {
  signIn(student)
  await upload()
  await userEvent.click(await screen.findByRole('button', { name: 'Create a card set · 2' }))
  expect(screen.queryByText('Create a quiz')).not.toBeInTheDocument()
  expect(await screen.findByLabelText('Term 1')).toHaveValue('Compiler')
  expect(screen.getByLabelText('Title')).toHaveValue('Geo')
})

test('the reason is shown when the file cannot be read', async () => {
  signIn(student)
  renderApp('/import')
  server.use(
    http.post('/api/v1/import/word', () =>
      HttpResponse.json({ status: 400, code: 'validation.word.old', args: [], fieldErrors: [] }, { status: 400 }),
    ),
  )
  await userEvent.upload(await screen.findByLabelText(/Choose a Word file/), new File(['x'], 'old.doc'))
  expect(await screen.findByRole('alert')).toHaveTextContent('save it as .docx')
})
