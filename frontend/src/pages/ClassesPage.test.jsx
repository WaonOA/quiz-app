import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student, teacher } from '../test/renderApp'

const assignment = (over = {}) => ({
  id: 1,
  quizId: 4,
  quizTitle: 'Algebra',
  classroomName: 'SE-2301',
  opensAt: '2026-12-01T10:00:00',
  dueAt: '2026-12-20T10:00:00',
  open: true,
  status: 'OPEN',
  attemptId: null,
  scorePercent: null,
  ...over,
})

test('a student joins a class by its code and sees the assignments', async () => {
  signIn(student)
  let joined = null
  server.use(
    http.get('/api/v1/classes', () =>
      HttpResponse.json(joined ? [{ id: 7, name: 'SE-2301', teacherName: 'Aru Teacher', studentCount: 1 }] : []),
    ),
    http.get('/api/v1/assignments', () =>
      HttpResponse.json(
        joined
          ? [
              assignment(),
              assignment({ id: 2, quizTitle: 'Late one', open: false, status: 'MISSED' }),
              assignment({ id: 3, quizTitle: 'Done one', status: 'DONE', attemptId: 70, scorePercent: 90 }),
            ]
          : [],
      ),
    ),
    http.post('/api/v1/classes/join', async ({ request }) => {
      joined = await request.json()
      return new HttpResponse(null, { status: 204 })
    }),
  )
  renderApp('/classes')
  await userEvent.type(await screen.findByLabelText('Join a class by its code'), '123456')
  await userEvent.click(screen.getByRole('button', { name: 'Join' }))
  const open = (await screen.findByText('Algebra')).closest('article')
  expect(joined).toEqual({ code: '123456' })
  expect(within(open).getByRole('link', { name: 'Start' })).toHaveAttribute('href', '/quizzes/4/take')
  const missed = screen.getByText('Late one').closest('article')
  expect(within(missed).queryByRole('link')).not.toBeInTheDocument()
  const done = screen.getByText('Done one').closest('article')
  expect(within(done).getByRole('link', { name: 'Result: 90%' })).toHaveAttribute('href', '/attempts/70')
})

test('a teacher assigns a published quiz and sees an error under the deadline', async () => {
  signIn(teacher)
  const sent = []
  server.use(
    http.get('/api/v1/classes/7', () =>
      HttpResponse.json({
        id: 7,
        name: 'SE-2301',
        joinCode: '123456',
        students: [{ id: 9, fullName: 'Dana', email: 'd@quiz.kz' }],
        assignments: [
          {
            ...assignment(),
            results: [
              { studentId: 9, studentName: 'Dana', attemptId: 70, scorePercent: 80 },
              { studentId: 10, studentName: 'Timur', attemptId: null, scorePercent: null },
            ],
          },
        ],
      }),
    ),
    http.get('/api/v1/quizzes/mine', () =>
      HttpResponse.json([
        { id: 4, title: 'Algebra', status: 'PUBLISHED' },
        { id: 5, title: 'Unfinished', status: 'DRAFT' },
      ]),
    ),
    http.post('/api/v1/classes/7/assignments', async ({ request }) => {
      sent.push(await request.json())
      const fieldErrors = [{ field: 'dueAt', code: 'validation.assignment.period', args: [] }]
      return HttpResponse.json(
        { status: 400, code: 'validation.form.fixFields', args: [], fieldErrors },
        { status: 400 },
      )
    }),
  )
  renderApp('/classes/7')
  expect(await screen.findByText('1 of 2 done')).toBeInTheDocument()
  const quiz = screen.getByLabelText('Quiz')
  await waitFor(() => expect(within(quiz).getByRole('option', { name: 'Algebra' })).toBeInTheDocument())
  expect(within(quiz).queryByRole('option', { name: 'Unfinished' })).not.toBeInTheDocument()
  await userEvent.selectOptions(quiz, '4')
  await userEvent.type(screen.getByLabelText('Deadline'), '2020-01-01T10:00')
  await userEvent.click(screen.getByRole('button', { name: 'Assign' }))
  expect(await screen.findByText('The deadline must be in the future and after the opening time.')).toBeInTheDocument()
  expect(sent).toEqual([{ quizId: 4, opensAt: null, dueAt: '2020-01-01T10:00' }])
})

test('the class statistics count what is done and leave out assignments that are not open yet', async () => {
  signIn(teacher)
  const result = (studentId, studentName, scorePercent) => ({
    studentId,
    studentName,
    attemptId: scorePercent === null ? null : studentId,
    scorePercent,
  })
  server.use(
    http.get('/api/v1/quizzes/mine', () => HttpResponse.json([])),
    http.get('/api/v1/classes/7', () =>
      HttpResponse.json({
        id: 7,
        name: 'SE-2301',
        joinCode: '123456',
        students: [
          { id: 9, fullName: 'Dana', email: 'd@quiz.kz' },
          { id: 10, fullName: 'Timur', email: 't@quiz.kz' },
          { id: 11, fullName: 'Zere', email: 'z@quiz.kz' },
        ],
        assignments: [
          { ...assignment(), results: [result(9, 'Dana', 50), result(10, 'Timur', 90), result(11, 'Zere', null)] },
          {
            ...assignment({ id: 2, quizTitle: 'Physics', status: 'CLOSED' }),
            results: [result(9, 'Dana', 70), result(10, 'Timur', null), result(11, 'Zere', null)],
          },
          {
            ...assignment({ id: 3, quizTitle: 'Later', status: 'UPCOMING' }),
            results: [result(9, 'Dana', null), result(10, 'Timur', null), result(11, 'Zere', null)],
          },
        ],
      }),
    ),
  )
  renderApp('/classes/7')
  const section = within((await screen.findByRole('heading', { name: 'Class statistics' })).closest('section'))
  const rows = section.getAllByRole('row').slice(1)
  expect(rows.map((r) => [...r.cells].map((c) => c.textContent))).toEqual([
    ['Timur', '90%', '—', '1 / 2', '90%'],
    ['Dana', '50%', '70%', '2 / 2', '60%'],
    ['Zere', '—', '—', '0 / 2', '—'],
  ])
  expect(section.queryByText('Later')).not.toBeInTheDocument()
  expect(section.getByText('70%', { selector: '.stat-value' })).toBeInTheDocument() // (50 + 90 + 70) / 3
  expect(section.getByText('50%', { selector: '.stat-value' })).toBeInTheDocument() // 3 of 6 done
})
