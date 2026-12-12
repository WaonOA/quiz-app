import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { ClassStatistics } from '../components/ClassStatistics'
import { FieldError, GeneralErrors } from '../components/FieldError'
import { NO_ERRORS, toFormErrors } from '../components/formErrors'
import { useI18n } from '../i18n/I18nProvider'
import { dateTime } from '../utils/date'
import { ErrorPage } from './ErrorPage'
import { usePageTitle } from '../hooks/usePageTitle'
import { PageStatus } from '../components/QueryStatus'

/** One class of the teacher: its students, the quizzes assigned to them and the results. */
export function ClassPage() {
  const { id } = useParams()
  const { t, tp } = useI18n()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const query = useQuery({ queryKey: ['classes', 'details', id], queryFn: () => api(`/classes/${id}`) })
  const remove = useMutation({
    mutationFn: (path) => api(`/classes/${id}${path}`, { method: 'DELETE' }),
    onSuccess: async (_, path) => {
      if (path === '') {
        navigate('/classes')
        queryClient.removeQueries({ queryKey: ['classes', 'details', id] })
      }
      await queryClient.invalidateQueries({ queryKey: ['classes'] })
    },
  })

  usePageTitle(query.data?.name)

  if (query.error instanceof ApiError) {
    const { status } = query.error
    return <ErrorPage status={status === 403 || status === 404 ? status : 500} />
  }
  const room = query.data
  if (!room) return <PageStatus query={query} />

  const confirmRemove = (question, path) => {
    if (window.confirm(question)) remove.mutate(path)
  }

  return (
    <main className="container">
      <div className="page-header">
        <div>
          <h1>{room.name}</h1>
          <p className="muted">
            {tp('plural.students', room.students.length)} · {t('classes.code')}{' '}
            <span className="code-badge">{room.joinCode}</span>
          </p>
        </div>
        <div className="row">
          <Link className="btn btn-secondary" to="/classes">
            {t('classes.back')}
          </Link>
          <button
            type="button"
            className="btn btn-danger-link"
            disabled={remove.isPending}
            onClick={() => confirmRemove(t('classes.delete.confirm', room.name), '')}
          >
            {t('common.delete')}
          </button>
        </div>
      </div>
      {remove.error && <GeneralErrors errors={toFormErrors(remove.error)} />}

      <ClassStatistics students={room.students} assignments={room.assignments} />

      <AssignForm classId={id} />

      <section className="section">
        <div className="section-title">
          <h2>{t('assignments.title')}</h2>
        </div>
        {room.assignments.length === 0 && (
          <div className="empty-state">
            <p>{t('assignments.empty.teacher')}</p>
          </div>
        )}
        {room.assignments.map((a) => (
          <AssignmentResults
            key={a.id}
            assignment={a}
            busy={remove.isPending}
            onDelete={() => confirmRemove(t('assignments.delete.confirm', a.quizTitle), `/assignments/${a.id}`)}
          />
        ))}
      </section>

      <section className="section">
        <div className="section-title">
          <h2>{t('classes.students')}</h2>
        </div>
        {room.students.length === 0 && (
          <div className="empty-state">
            <p>{t('classes.students.empty', room.joinCode)}</p>
          </div>
        )}
        <ul className="class-list">
          {room.students.map((s) => (
            <li key={s.id}>
              <div>
                <strong>{s.fullName}</strong> <span className="muted">{s.email}</span>
              </div>
              <button
                type="button"
                className="btn btn-danger-link btn-sm"
                disabled={remove.isPending}
                onClick={() => confirmRemove(t('classes.removeStudent.confirm', s.fullName), `/students/${s.id}`)}
              >
                {t('classes.removeStudent')}
              </button>
            </li>
          ))}
        </ul>
      </section>
    </main>
  )
}

function AssignForm({ classId }) {
  const { t } = useI18n()
  const queryClient = useQueryClient()
  const quizzes = useQuery({ queryKey: ['quizzes', 'mine'], queryFn: () => api('/quizzes/mine') })
  const published = quizzes.data?.filter((q) => q.status === 'PUBLISHED') ?? []
  const [form, setForm] = useState({ quizId: '', opensAt: '', dueAt: '' })
  const set = (name) => (e) => setForm((f) => ({ ...f, [name]: e.target.value }))
  const assign = useMutation({
    mutationFn: () =>
      api(`/classes/${classId}/assignments`, {
        method: 'POST',
        json: { quizId: Number(form.quizId), opensAt: form.opensAt || null, dueAt: form.dueAt },
      }),
    onSuccess: async () => {
      setForm({ quizId: '', opensAt: '', dueAt: '' })
      await queryClient.invalidateQueries({ queryKey: ['classes', 'details', classId] })
    },
  })
  const errors = assign.error ? toFormErrors(assign.error) : NO_ERRORS
  const hasFieldErrors = Object.keys(errors.fields).length > 0

  return (
    <form
      className="panel assign-form"
      onSubmit={(e) => {
        e.preventDefault()
        if (!assign.isPending) assign.mutate()
      }}
    >
      <h2>{t('assignments.new')}</h2>
      {!hasFieldErrors && <GeneralErrors errors={errors} />}
      <div className="assign-fields">
        <div className="form-group">
          <label htmlFor="assignQuiz">{t('stats.quiz')}</label>
          <select id="assignQuiz" className="select" value={form.quizId} onChange={set('quizId')}>
            <option value="">{t('assignments.pickQuiz')}</option>
            {published.map((q) => (
              <option key={q.id} value={q.id}>
                {q.title}
              </option>
            ))}
          </select>
          <FieldError error={errors.fields.quizId} />
        </div>
        <div className="form-group">
          <label htmlFor="assignOpens">{t('assignments.opensAt')}</label>
          <input
            id="assignOpens"
            className="input"
            type="datetime-local"
            value={form.opensAt}
            onChange={set('opensAt')}
          />
          <FieldError error={errors.fields.opensAt} />
        </div>
        <div className="form-group">
          <label htmlFor="assignDue">{t('assignments.dueAt')}</label>
          <input
            id="assignDue"
            className={`input${errors.fields.dueAt ? ' is-invalid' : ''}`}
            type="datetime-local"
            value={form.dueAt}
            onChange={set('dueAt')}
          />
          <FieldError error={errors.fields.dueAt} />
        </div>
        <button type="submit" className="btn btn-primary" disabled={assign.isPending || !form.quizId || !form.dueAt}>
          {t('assignments.assign')}
        </button>
      </div>
    </form>
  )
}

function AssignmentResults({ assignment: a, busy, onDelete }) {
  const { t, lang } = useI18n()
  const done = a.results.filter((r) => r.attemptId !== null).length
  return (
    <details className="card assignment-results">
      <summary>
        <strong>{a.quizTitle}</strong>
        <span className="tag tag-muted">{t(`assignments.status.${a.status}`)}</span>
        <span className="muted small">
          {a.status === 'UPCOMING'
            ? t('assignments.opens', dateTime(lang, a.opensAt))
            : t('assignments.due', dateTime(lang, a.dueAt))}
        </span>
        <span className="spacer" />
        <span>{t('assignments.doneOf', done, a.results.length)}</span>
      </summary>
      <div className="table-wrap">
        <table className="table">
          <thead>
            <tr>
              <th scope="col">{t('stats.col.student')}</th>
              <th scope="col" className="num">
                {t('attempts.col.score')}
              </th>
              <th scope="col">
                <span className="visually-hidden">{t('common.actions')}</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {a.results.map((r) => (
              <tr key={r.studentId}>
                <td>{r.studentName}</td>
                {r.attemptId === null ? (
                  <td className="muted num" colSpan={2}>
                    {t('assignments.notDone')}
                  </td>
                ) : (
                  <>
                    <td className="num">
                      <strong>{r.scorePercent}%</strong>
                    </td>
                    <td className="num">
                      <Link className="btn btn-secondary btn-sm" to={`/statistics/attempts/${r.attemptId}`}>
                        {t('common.view')}
                      </Link>
                    </td>
                  </>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <button type="button" className="btn btn-danger-link btn-sm" disabled={busy} onClick={onDelete}>
        {t('assignments.delete')}
      </button>
    </details>
  )
}
