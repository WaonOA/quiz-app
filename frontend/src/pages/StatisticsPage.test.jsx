import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, expect, test, vi } from 'vitest'
import { unzipText } from '../test/unzip'
import { server } from '../test/server'
import { renderApp, signIn, teacher } from '../test/renderApp'

beforeEach(() => {
  signIn(teacher)
  server.use(
    http.get('/api/v1/statistics/quizzes/:id/attempts', () => HttpResponse.json([])),
    http.get('/api/v1/statistics/quizzes/:id/questions', () => HttpResponse.json([])),
  )
})

const stats = (over = {}) => ({
  quizzes: [
    { id: 4, title: 'Algebra' },
    { id: 5, title: 'Biology' },
  ],
  selectedQuizId: 4,
  period: 'ALL',
  averageScore: 72,
  attempts: 10,
  completedAttempts: 8,
  completionRate: 80,
  distribution: [0, 1, 2, 3, 2],
  hardestQuestions: [{ questionId: 1, text: 'Hard one', type: 'MULTIPLE_CHOICE', answers: 8, correctPercent: 25 }],
  leaderboard: [
    { place: 1, studentId: 9, studentName: 'Dana', bestScore: 100, timeSpentSeconds: 61, leftPageCount: 3 },
    { place: 2, studentId: 8, studentName: 'Timur', bestScore: 90, timeSpentSeconds: 70, leftPageCount: 0 },
  ],
  ...over,
})

test('statistics show the numbers, five bars with range labels and the leaderboard', async () => {
  server.use(http.get('/api/v1/statistics', () => HttpResponse.json(stats())))
  renderApp('/statistics')
  expect(await screen.findByText('72%')).toBeInTheDocument()
  expect(screen.getByText('8 of 10 completed')).toBeInTheDocument()
  const chart = screen.getByRole('img', { name: 'Score distribution' })
  expect(chart.querySelectorAll('.bar')).toHaveLength(5)
  for (const label of ['0–20', '21–40', '41–60', '61–80', '81–100']) expect(screen.getByText(label)).toBeInTheDocument()
  const row = screen.getByText('Dana').closest('tr')
  expect(within(row).getByText('100%')).toBeInTheDocument()
  expect(within(row).getByText('1:01')).toBeInTheDocument()
  expect(within(row).getByText('Times left the page: 3')).toBeInTheDocument()
  expect(within(screen.getByText('Timur').closest('tr')).queryByText(/left the page/)).not.toBeInTheDocument()
})

test('picking a quiz puts it in the address and reloads', async () => {
  const asked = []
  server.use(
    http.get('/api/v1/statistics', ({ request }) => {
      const quizId = new URL(request.url).searchParams.get('quizId')
      asked.push(quizId)
      return HttpResponse.json(stats({ selectedQuizId: quizId ? Number(quizId) : 4 }))
    }),
  )
  const { router } = renderApp('/statistics?quizId=4')
  await userEvent.selectOptions(await screen.findByLabelText('Quiz'), '5')
  await waitFor(() => expect(asked.at(-1)).toBe('5'))
  expect(router.state.location.search).toContain('quizId=5')
})

test('a teacher without quizzes is asked to create one', async () => {
  server.use(http.get('/api/v1/statistics', () => HttpResponse.json(stats({ quizzes: [], selectedQuizId: null }))))
  renderApp('/statistics')
  expect(await screen.findByText('Create and publish a quiz to start collecting statistics.')).toBeInTheDocument()
})

test('Download Excel saves a workbook with the summary, the leaderboard, hard questions and every attempt', async () => {
  let blob = null
  let name = null
  URL.createObjectURL = (b) => {
    blob = b
    return 'blob:xlsx'
  }
  URL.revokeObjectURL = () => {}
  const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function () {
    name = this.download
  })
  server.use(
    http.get('/api/v1/statistics', () => HttpResponse.json(stats())),
    http.get('/api/v1/statistics/quizzes/4/attempts', () =>
      HttpResponse.json([
        attempt({ leftPageCount: 2 }),
        attempt({ attemptId: 71, studentName: 'Timur', completed: false }),
      ]),
    ),
  )
  renderApp('/statistics')
  await userEvent.click(await screen.findByRole('button', { name: 'Download Excel' }))
  await waitFor(() => expect(blob).not.toBeNull())
  click.mockRestore()
  expect(name).toBe('Statistics - Algebra.xlsx')
  const files = await unzipText(blob)
  const book = files['xl/workbook.xml']
  for (const sheet of ['Summary', 'Leaderboard', 'Hardest questions', 'All attempts'])
    expect(book).toContain(`name="${sheet}"`)
  const [summary, board, hardest, attempts] = [1, 2, 3, 4].map((n) => files[`xl/worksheets/sheet${n}.xml`])
  expect(summary).toContain('Algebra')
  expect(summary).toContain('All time')
  expect(summary).toContain('<v>72</v>')
  expect(board).toContain('Dana')
  expect(board).toContain('<v>100</v>')
  expect(board).toContain('<v>3</v>')
  expect(hardest).toContain('Hard one')
  expect(hardest).toContain('<v>25</v>')
  expect(attempts).toContain('Timur')
  expect(attempts).toContain('Not finished')
  expect(attempts).toContain('<v>2</v>')
})

const attempt = (over = {}) => ({
  attemptId: 70,
  studentId: 9,
  studentName: 'Dana',
  startedAt: '2026-12-01T10:15:00',
  completed: true,
  scorePercent: 50,
  correctCount: 1,
  incorrectCount: 1,
  timeSpentSeconds: 61,
  live: false,
  ...over,
})

test('the teacher opens the answers of one student from the list of attempts', async () => {
  server.use(
    http.get('/api/v1/statistics', () => HttpResponse.json(stats({ leaderboard: [] }))),
    http.get('/api/v1/statistics/quizzes/4/attempts', () =>
      HttpResponse.json([
        attempt({ leftPageCount: 2 }),
        attempt({ attemptId: 71, studentName: 'Timur', completed: false, leftPageCount: 0 }),
      ]),
    ),
    http.get('/api/v1/statistics/attempts/70', () =>
      HttpResponse.json({
        studentId: 9,
        studentName: 'Dana',
        finishedAt: '2026-12-01T10:16:01',
        leftPageCount: 2,
        result: {
          attemptId: 70,
          quizId: 4,
          quizTitle: 'Algebra',
          scorePercent: 50,
          correctCount: 1,
          incorrectCount: 1,
          timeSpentSeconds: 61,
          live: false,
          items: [
            {
              number: 1,
              type: 'SINGLE_CHOICE',
              questionText: '2 + 2 = ?',
              correct: false,
              selectedAnswers: [{ id: 1, letter: 'A', text: '5' }],
              correctAnswers: [{ id: 2, letter: 'B', text: '4' }],
            },
          ],
        },
      }),
    ),
  )
  renderApp('/statistics?quizId=4')
  const unfinished = (await screen.findByText('Timur')).closest('tr')
  expect(within(unfinished).getByText('Not finished')).toBeInTheDocument()
  expect(within(unfinished).queryByRole('link')).not.toBeInTheDocument()
  expect(within(screen.getByText('Dana').closest('tr')).getByText('Times left the page: 2')).toBeInTheDocument()
  await userEvent.click(within(screen.getByText('Dana').closest('tr')).getByRole('link', { name: 'View' }))
  expect(await screen.findByRole('heading', { name: 'Dana' })).toBeInTheDocument()
  expect(screen.getByText('A. 5')).toBeInTheDocument()
  expect(screen.getByText('B. 4')).toBeInTheDocument()
  expect(screen.getByText('Times left the page: 2')).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Retry quiz' })).not.toBeInTheDocument()
})

test('the analysis names hard questions and the most common wrong answer', async () => {
  const option = (id, letter, text, correct, count) => ({ id, letter, text, correct, count })
  server.use(
    http.get('/api/v1/statistics', () => HttpResponse.json(stats())),
    http.get('/api/v1/statistics/quizzes/4/questions', () =>
      HttpResponse.json([
        {
          questionId: 1,
          type: 'SINGLE_CHOICE',
          text: '2 + 2 × 2',
          answers: 10,
          correctPercent: 30,
          skipped: 1,
          difficulty: 'HARD',
          options: [option(1, 'A', '8', false, 6), option(2, 'B', '6', true, 3)],
          topWrong: { option: { id: 1, letter: 'A', text: '8' }, texts: [], count: 6 },
        },
        {
          questionId: 2,
          type: 'FILL_BLANK',
          text: 'Capital of France',
          answers: 10,
          correctPercent: 95,
          skipped: 0,
          difficulty: 'EASY',
          options: [],
          topWrong: { option: null, texts: ['Rome'], count: 1 },
        },
      ]),
    ),
  )
  renderApp('/statistics')
  const hard = (await screen.findByText('2 + 2 × 2')).closest('li')
  expect(within(hard).getByText('Too hard')).toBeInTheDocument()
  expect(hard.querySelector('.analysis-wrong')).toHaveTextContent('A. 8 (6 · 60%)')
  const easy = screen.getByText('Capital of France').closest('li')
  expect(within(easy).getByText('Too easy')).toBeInTheDocument()
  expect(easy.querySelector('.analysis-wrong')).toHaveTextContent('Rome (1 · 10%)')
})
