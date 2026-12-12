import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { api } from '../api/client'
import { useAuth } from '../auth/AuthProvider'
import { FieldError, GeneralErrors } from '../components/FieldError'
import { NO_ERRORS, toFormErrors } from '../components/formErrors'
import { useI18n } from '../i18n/I18nProvider'
import { dateTime } from '../utils/date'
import { usePageTitle } from '../hooks/usePageTitle'
import { QueryStatus } from '../components/QueryStatus'

/** Teachers create classes here; students join them and see their assignments. */
export function ClassesPage() {
  const { user } = useAuth()
  const { t } = useI18n()
  const isTeacher = user.role === 'TEACHER'
  usePageTitle(t('nav.classes'))
  return (
    <main className="container">
      <div className="page-header">
        <div>
          <h1>{t('nav.classes')}</h1>
          <p className="muted">{t(isTeacher ? 'classes.subtitle.teacher' : 'classes.subtitle.student')}</p>
        </div>
      </div>
      {isTeacher ? (
        <TeacherClasses />
      ) : (
        <>
          <Assignments />
          <StudentClasses />
        </>
      )}
    </main>
  )
}

/** One text field with a button: the class name for a teacher, the class code for a student. */
function OneFieldForm({ id, label, button, field, inputProps, onSend }) {
  const queryClient = useQueryClient()
  const [value, setValue] = useState('')
  const send = useMutation({
    mutationFn: () => onSend(value.trim()),
    onSuccess: async () => {
      setValue('')
      await queryClient.invalidateQueries({ queryKey: ['classes'] })
    },
  })
  const errors = send.error ? toFormErrors(send.error) : NO_ERRORS
  return (
    <form
      className="panel class-form"
      onSubmit={(e) => {
        e.preventDefault()
        if (!send.isPending) send.mutate()
      }}
    >
      <GeneralErrors errors={errors.fields[field] ? NO_ERRORS : errors} />
      <label htmlFor={id}>{label}</label>
      <div className="row">
        <input
          id={id}
          className={`input${errors.fields[field] ? ' is-invalid' : ''}`}
          value={value}
          onChange={(e) => setValue(e.target.value)}
          {...inputProps}
        />
        <button type="submit" className="btn btn-primary" disabled={send.isPending || value.trim() === ''}>
          {button}
        </button>
      </div>
      <FieldError error={errors.fields[field]} />
    </form>
  )
}

function useClasses() {
  return useQuery({ queryKey: ['classes', 'list'], queryFn: () => api('/classes') })
}

function TeacherClasses() {
  const { t, tp } = useI18n()
  const classes = useClasses()
  return (
    <>
      <OneFieldForm
        id="className"
        label={t('classes.new')}
        button={t('classes.create')}
        field="name"
        inputProps={{ maxLength: 100, placeholder: 'SE-2301' }}
        onSend={(name) => api('/classes', { method: 'POST', json: { name } })}
      />
      <QueryStatus query={classes} />
      {classes.data?.length === 0 && (
        <div className="empty-state">
          <h3>{t('classes.empty.title')}</h3>
          <p>{t('classes.empty.teacher')}</p>
        </div>
      )}
      <div className="quiz-grid">
        {classes.data?.map((c) => (
          <Link key={c.id} className="card class-card" to={`/classes/${c.id}`}>
            <h3>{c.name}</h3>
            <p className="muted">{tp('plural.students', c.studentCount)}</p>
            <p className="muted small">
              {t('dashboard.code')} <span className="code-badge">{c.joinCode}</span>
            </p>
          </Link>
        ))}
      </div>
    </>
  )
}

function StudentClasses() {
  const { t } = useI18n()
  const classes = useClasses()
  const queryClient = useQueryClient()
  const leave = useMutation({
    mutationFn: (id) => api(`/classes/${id}/membership`, { method: 'DELETE' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['classes'] }),
  })
  return (
    <section className="section">
      <div className="section-title">
        <h2>{t('classes.mine')}</h2>
      </div>
      <OneFieldForm
        id="classCode"
        label={t('classes.join')}
        button={t('classes.join.submit')}
        field="code"
        inputProps={{ maxLength: 6, inputMode: 'numeric', placeholder: '000000', autoComplete: 'off' }}
        onSend={(code) => api('/classes/join', { method: 'POST', json: { code } })}
      />
      <QueryStatus query={classes} />
      <ul className="class-list">
        {classes.data?.map((c) => (
          <li key={c.id}>
            <div>
              <strong>{c.name}</strong> <span className="muted">{c.teacherName}</span>
            </div>
            <button
              type="button"
              className="btn btn-danger-link btn-sm"
              disabled={leave.isPending}
              onClick={() => {
                if (window.confirm(t('classes.leave.confirm', c.name))) leave.mutate(c.id)
              }}
            >
              {t('classes.leave')}
            </button>
          </li>
        ))}
      </ul>
    </section>
  )
}

const STATUS_TAG = { OPEN: 'tag-success', DONE: 'tag-success', MISSED: 'tag-draft', UPCOMING: 'tag-muted' }

function Assignments() {
  const { t, lang } = useI18n()
  // Under ['classes'], so joining or leaving a class refreshes the list.
  const query = useQuery({ queryKey: ['classes', 'assignments'], queryFn: () => api('/assignments') })
  const { data } = query
  if (!data) return <QueryStatus query={query} />
  return (
    <section className="section">
      <div className="section-title">
        <h2>{t('assignments.title')}</h2>
      </div>
      {data.length === 0 ? (
        <div className="empty-state">
          <p>{t('assignments.empty')}</p>
        </div>
      ) : (
        <div className="quiz-grid">
          {data.map((a) => (
            <article key={a.id} className="card assignment-card">
              <div className="row">
                <span className={`tag ${STATUS_TAG[a.status]}`}>{t(`assignments.status.${a.status}`)}</span>
                <span className="muted small">{a.classroomName}</span>
              </div>
              <h3>{a.quizTitle}</h3>
              <p className="muted small">
                {a.status === 'UPCOMING'
                  ? t('assignments.opens', dateTime(lang, a.opensAt))
                  : t('assignments.due', dateTime(lang, a.dueAt))}
              </p>
              <div className="row">
                {a.attemptId !== null && (
                  <Link className="btn btn-secondary btn-sm" to={`/attempts/${a.attemptId}`}>
                    {t('assignments.result', a.scorePercent)}
                  </Link>
                )}
                {a.open && (
                  <Link
                    className={`btn btn-sm ${a.attemptId === null ? 'btn-primary' : 'btn-secondary'}`}
                    to={`/quizzes/${a.quizId}/take`}
                  >
                    {t(a.attemptId === null ? 'dashboard.catalog.start' : 'result.retry')}
                  </Link>
                )}
              </div>
            </article>
          ))}
        </div>
      )}
    </section>
  )
}
