import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student } from '../test/renderApp'

const set = (over = {}) => ({
  id: 5,
  title: 'Animals',
  description: null,
  ownerName: 'Dana Student',
  mine: true,
  shared: true,
  cardCount: 2,
  learnedCount: 1,
  cards: [
    { id: 11, term: 'cat', definition: 'кот', learned: true },
    { id: 12, term: 'dog', definition: 'пёс', learned: false },
  ],
  ...over,
})

beforeEach(() => signIn(student))

test('a pasted list becomes cards and the set is saved without empty rows', async () => {
  let saved
  server.use(
    http.post('/api/v1/card-sets', async ({ request }) => {
      saved = await request.json()
      return HttpResponse.json({ id: 5 }, { status: 201 })
    }),
    http.get('/api/v1/card-sets/5', () => HttpResponse.json(set())),
  )
  const { router } = renderApp('/sets/new')
  await userEvent.type(await screen.findByLabelText('Title'), 'Animals')
  await userEvent.click(screen.getByText('Import from text'))
  await userEvent.click(screen.getByLabelText(/One card per line/))
  await userEvent.paste('cat - кот\nno separator\ndog - пёс')
  expect(screen.getByText('Skipped lines without a separator or too long: 2')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Add to the set · 2 cards' }))
  expect(screen.getByLabelText('Term 2')).toHaveValue('dog')
  await userEvent.click(screen.getByRole('button', { name: 'Add a card' }))
  await userEvent.click(screen.getByRole('button', { name: /^Save/ }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/sets/5'))
  expect(saved.cards).toEqual([
    { id: null, term: 'cat', definition: 'кот' },
    { id: null, term: 'dog', definition: 'пёс' },
  ])
})

test('editing keeps card ids and an error is shown at its card', async () => {
  let saved
  server.use(
    http.get('/api/v1/card-sets/5', () => HttpResponse.json(set())),
    http.put('/api/v1/card-sets/5', async ({ request }) => {
      saved = await request.json()
      return HttpResponse.json(
        {
          status: 400,
          code: 'error.fixFields',
          args: [],
          fieldErrors: [{ field: 'cards[1].term', code: 'validation.card.term', args: [] }],
        },
        { status: 400 },
      )
    }),
  )
  renderApp('/sets/5/edit')
  await userEvent.clear(await screen.findByLabelText('Term 2'))
  await userEvent.click(screen.getByRole('button', { name: /^Save/ }))
  expect(await screen.findByText('Enter the term.')).toBeInTheDocument()
  expect(screen.getByLabelText('Term 2')).toHaveClass('is-invalid')
  expect(saved.cards.map((c) => c.id)).toEqual([11, 12])
})

test("someone else's shared set can be learned but not edited", async () => {
  server.use(http.get('/api/v1/card-sets/5', () => HttpResponse.json(set({ mine: false, ownerName: 'Aru' }))))
  renderApp('/sets/5')
  expect(await screen.findByRole('link', { name: 'Learn' })).toHaveAttribute('href', '/sets/5/learn')
  expect(screen.queryByRole('link', { name: 'Edit' })).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Delete' })).not.toBeInTheDocument()
})

test('a term is chosen, then typed, then the set is learned', async () => {
  const sent = []
  const steps = [
    { recognized: 0, learned: 0, question: { cardId: 11, definition: 'кот', options: ['dog', 'cat'] } },
    { recognized: 1, learned: 0, question: { cardId: 11, definition: 'кот', options: [] } },
    { recognized: 0, learned: 1, question: null },
  ]
  server.use(
    http.get('/api/v1/card-sets/5/learn', () =>
      HttpResponse.json({ title: 'Animals', total: 1, ...steps[sent.filter((a) => a === 'cat').length] }),
    ),
    http.post('/api/v1/card-sets/5/learn', async ({ request }) => {
      const { answer } = await request.json()
      sent.push(answer)
      const correct = answer === 'cat'
      return HttpResponse.json({ correct, term: 'cat', learned: correct && sent.length === 3 })
    }),
  )
  renderApp('/sets/5/learn')
  const press = (name) => userEvent.click(screen.getByRole('button', { name }))
  await userEvent.click(await screen.findByRole('radio', { name: /dog/ }))
  await press('Check')
  expect(await screen.findByRole('status')).toHaveTextContent('Incorrect')
  expect(screen.getByRole('radio', { name: /cat/ }).closest('label')).toHaveClass('correct')
  await press('Next')
  await waitFor(() => expect(screen.getByRole('button', { name: 'Check' })).toBeDisabled())
  await userEvent.click(screen.getByRole('radio', { name: /cat/ }))
  await press('Check')
  await screen.findByRole('status')
  await press('Next')
  await userEvent.type(await screen.findByRole('textbox'), 'cat{Enter}')
  expect(await screen.findByRole('status')).toHaveTextContent('learned')
  await userEvent.keyboard('{Enter}') // the focus stays in the field
  expect(await screen.findByText('The whole set is learned!')).toBeInTheDocument()
  expect(sent).toEqual(['dog', 'cat', 'cat'])
})

test('the catalog shows public sets of other people and finds them', async () => {
  const asked = []
  const found = [set({ id: 8, title: 'Planets', mine: false, ownerName: 'Aru', cards: null })]
  server.use(
    http.get('/api/v1/card-sets', () => HttpResponse.json([set({ cards: null })])),
    http.get('/api/v1/card-sets/catalog', ({ request }) => {
      const params = new URL(request.url).searchParams
      asked.push([params.get('q'), params.get('page')])
      const items = params.get('q') === 'zzz' ? [] : found
      return HttpResponse.json({
        items,
        page: 0,
        size: 12,
        totalItems: items.length * 13,
        totalPages: items.length * 2,
      })
    }),
  )
  renderApp('/sets')
  const catalog = within((await screen.findByRole('heading', { name: 'Card catalog' })).closest('section'))
  expect((await catalog.findByText('Planets')).closest('a')).toHaveAttribute('href', '/sets/8')
  expect(catalog.getByText(/by Aru/)).toBeInTheDocument()
  expect(catalog.queryByText('Animals')).not.toBeInTheDocument()
  await userEvent.click(catalog.getByRole('button', { name: 'Next' }))
  await waitFor(() => expect(asked).toContainEqual([null, '1']))
  await userEvent.type(catalog.getByRole('searchbox'), 'zzz')
  expect(await catalog.findByText('No card sets here yet')).toBeInTheDocument()
  expect(asked.at(-1)).toEqual(['zzz', '0'])
})
