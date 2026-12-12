import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student } from '../test/renderApp'

const card = (questionId, text, answer) => ({
  questionId,
  type: 'SINGLE_CHOICE',
  text,
  imageUrl: null,
  answers: [{ id: 1, letter: 'A', text: answer }],
  texts: [],
  explanation: null,
})

test('a card that was not known comes back until it is', async () => {
  signIn(student)
  server.use(
    http.get('/api/v1/quizzes/3/cards', () =>
      HttpResponse.json({
        quizId: 3,
        quizTitle: 'Geo',
        cards: [card(1, 'France?', 'Paris'), card(2, 'Italy?', 'Rome')],
      }),
    ),
  )
  renderApp('/quizzes/3/cards')
  const flip = async (text) => userEvent.click(await screen.findByRole('button', { name: new RegExp(text) }))
  const press = (name) => userEvent.click(screen.getByRole('button', { name }))
  await flip('France')
  expect(screen.getByText('Paris')).toBeInTheDocument()
  await press('Repeat later')
  expect(screen.queryByText('Paris')).not.toBeInTheDocument()
  await flip('Italy')
  await press('I know it')
  await flip('France')
  await press('I know it')
  expect(screen.getByText('All cards are learned!')).toBeInTheDocument()
})
