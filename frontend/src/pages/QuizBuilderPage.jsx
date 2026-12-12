import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router'
import { api } from '../api/client'
import { saveQuiz } from '../api/saveQuiz'
import { QuestionEditor } from '../builder/QuestionEditor'
import * as S from '../builder/quizFormState'
import { AddQuestions } from '../builder/AddQuestions'
import { WordQuestions } from '../builder/WordQuestions'
import { FieldError, GeneralErrors } from '../components/FieldError'
import { NO_ERRORS, toFormErrors } from '../components/formErrors'
import { useI18n } from '../i18n/I18nProvider'
import { categoryLabel } from '../utils/category'
import { ErrorPage } from './ErrorPage'
import { ApiError } from '../api/client'
import { classroomLink } from '../utils/classroom'
import { usePageTitle } from '../hooks/usePageTitle'
import { PageStatus } from '../components/QueryStatus'
import { useShowFirstError } from '../hooks/useShowFirstError'
import { useUnsavedChanges } from '../hooks/useUnsavedChanges'

export function QuizBuilderPage() {
  const { id } = useParams()
  const quizId = id ? Number(id) : undefined
  const loaded = useQuery({
    queryKey: ['quiz-form', quizId ?? 'new'],
    queryFn: async () =>
      quizId ? await api(`/quizzes/${quizId}/edit`) : { quiz: null, form: await api('/quizzes/new-form') },
    gcTime: 0,
    // The form is loaded once: a refetch (tab focus, reconnect) must never replace unsaved edits.
    staleTime: Infinity,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  })

  if (loaded.error instanceof ApiError && (loaded.error.status === 403 || loaded.error.status === 404)) {
    return <ErrorPage status={loaded.error.status} />
  }
  if (!loaded.data) return <PageStatus query={loaded} />
  return <Builder key={quizId ?? 'new'} quizId={quizId} quiz={loaded.data.quiz} initial={loaded.data.form} />
}

function Builder({ quizId, quiz, initial }) {
  const { t, tp, has } = useI18n()
  const notice = useLocation().state?.success
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [form, setForm] = useState(() => S.toDraft(initial))
  const [start] = useState(form)
  const saved = useUnsavedChanges(form !== start)
  usePageTitle(form.title || t('quiz.builder.create'))
  const [errors, setErrors] = useState(NO_ERRORS)
  useShowFirstError(errors, '#quiz-form')
  const [imageErrors, setImageErrors] = useState({})
  const categories = useQuery({ queryKey: ['categories'], queryFn: () => api('/categories') })

  // Free the image previews when leaving the page.
  useEffect(
    () => () => form.questions.forEach((q) => q.preview && URL.revokeObjectURL(q.preview)),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [],
  )

  const save = useMutation({
    mutationFn: (publish) => {
      const images = new Map()
      form.questions.forEach((q, i) => q.file && images.set(i, q.file))
      return saveQuiz(S.toForm(form), images, { id: quizId, publish })
    },
    onSuccess: async (_saved, publish) => {
      saved()
      await queryClient.invalidateQueries({ queryKey: ['quizzes'] })
      navigate('/dashboard', { state: { success: publish ? 'quiz.builder.published' : 'quiz.builder.saved' } })
    },
    onError: (error) => {
      const found = toFormErrors(error)
      setErrors(found)
      if (!Object.keys(found.fields).length) window.scrollTo?.({ top: 0, behavior: 'smooth' })
    },
  })

  const startLive = useMutation({
    mutationFn: () => api(`/live?quizId=${quizId}`, { method: 'POST' }),
    onSuccess: (ref) => navigate(`/live/${ref.sessionId}/host`),
  })

  function submit(e) {
    e.preventDefault()
    const submitter = e.nativeEvent.submitter
    if (!save.isPending) save.mutate(submitter?.value === 'publish')
  }

  const set = (patch) => setForm((f) => ({ ...f, ...patch }))
  const field = (name) => errors.fields[name]
  const published = quiz?.status === 'PUBLISHED'
  const wrong = Object.keys(errors.fields).flatMap((name) => name.match(/^questions\[(\d+)]/)?.[1] ?? [])
  const wrongNumbers = [...new Set(wrong.map((i) => Number(i) + 1))].sort((a, b) => a - b)

  return (
    <main className="container">
      <div className="page-header">
        <div>
          <Link className="small" to="/dashboard">
            ← {t('common.backToDashboard')}
          </Link>
          <h1>{t(quizId ? 'quiz.builder.edit' : 'quiz.builder.create')}</h1>
          <p className="muted">{t(published ? 'enum.quizStatus.PUBLISHED' : 'enum.quizStatus.DRAFT')}</p>
        </div>
        {published && (
          <button
            type="button"
            className="btn btn-primary"
            disabled={startLive.isPending}
            onClick={() => startLive.mutate()}
          >
            ▶ {t('live.start')}
          </button>
        )}
      </div>

      {notice && (
        <div className="alert alert-success" role="status">
          {t(notice)}
        </div>
      )}

      {startLive.isError && (
        <div className="alert alert-error" role="alert">
          {startLive.error instanceof ApiError
            ? t(startLive.error.body.code, ...startLive.error.body.args)
            : t('error.generic.text')}
        </div>
      )}

      <form id="quiz-form" noValidate onSubmit={submit}>
        <GeneralErrors errors={errors} />

        <div className="builder-layout">
          <aside className="builder-aside">
            {quiz && (
              <section className="panel join-code-box" style={{ marginBottom: 16 }}>
                <span className="muted">{t('quiz.builder.joinCode')}</span>
                <span className="code-badge">{quiz.joinCode}</span>
                <span className={`tag ${published ? 'tag-success' : 'tag-draft'}`}>
                  {t(`enum.quizStatus.${quiz.status}`)}
                </span>
                <span className="muted small">
                  {t(published ? 'quiz.builder.joinCode.published' : 'quiz.builder.joinCode.draft')}
                </span>
                {published && (
                  <a
                    className="btn btn-secondary btn-sm"
                    href={classroomLink(quizId, quiz.joinCode, form.title)}
                    target="_blank"
                    rel="noreferrer"
                  >
                    {t('quiz.builder.classroom')}
                  </a>
                )}
              </section>
            )}

            <section className="panel builder-panel">
              <h2>{t('quiz.builder.details')}</h2>
              <div className="builder-details">
                <div className="form-group full">
                  <label htmlFor="title">{t('quiz.builder.title')}</label>
                  <input
                    id="title"
                    className={`input${field('title') ? ' is-invalid' : ''}`}
                    maxLength={150}
                    placeholder={t('quiz.builder.title.placeholder')}
                    value={form.title}
                    onChange={(e) => set({ title: e.target.value })}
                  />
                  <FieldError error={field('title')} />
                </div>
                <div className="form-group full">
                  <label htmlFor="description">{t('quiz.builder.description')}</label>
                  <textarea
                    id="description"
                    className={`textarea${field('description') ? ' is-invalid' : ''}`}
                    maxLength={1000}
                    placeholder={t('quiz.builder.description.placeholder')}
                    value={form.description}
                    onChange={(e) => set({ description: e.target.value })}
                  />
                  <FieldError error={field('description')} />
                </div>
                <div className="form-group">
                  <label htmlFor="categoryId">{t('quiz.builder.category')}</label>
                  <select
                    id="categoryId"
                    className={`select${field('categoryId') ? ' is-invalid' : ''}`}
                    value={form.categoryId ?? ''}
                    onChange={(e) => set({ categoryId: e.target.value ? Number(e.target.value) : null })}
                  >
                    <option value="">{t('quiz.builder.category.choose')}</option>
                    {categories.data?.map((c) => (
                      <option key={c.id} value={c.id}>
                        {categoryLabel(t, has, c.code, c.name)}
                      </option>
                    ))}
                  </select>
                  <FieldError error={field('categoryId')} />
                </div>
                <div className="form-group">
                  <span className="label">{t('quiz.builder.visibility')}</span>
                  <label className="toggle">
                    <input
                      type="checkbox"
                      checked={form.publicQuiz}
                      onChange={(e) => set({ publicQuiz: e.target.checked })}
                    />
                    <span className="toggle-track" />
                    <span>{t(form.publicQuiz ? 'quiz.visibility.public' : 'quiz.visibility.private')}</span>
                  </label>
                  <p className="muted small toggle-hint">{t('quiz.builder.visibility.hint')}</p>
                </div>
                <div className="form-group">
                  <span className="label">{t('quiz.builder.order')}</span>
                  <label className="toggle">
                    <input
                      type="checkbox"
                      checked={!!form.shuffleQuestions}
                      onChange={(e) => set({ shuffleQuestions: e.target.checked })}
                    />
                    <span className="toggle-track" />
                    <span>{t('quiz.builder.shuffle')}</span>
                  </label>
                  <p className="muted small toggle-hint">{t('quiz.builder.shuffle.hint')}</p>
                </div>
                <div className="form-group">
                  <span className="label">{t('cards.title')}</span>
                  <label className="toggle">
                    <input
                      type="checkbox"
                      checked={!!form.flashcards}
                      onChange={(e) => set({ flashcards: e.target.checked })}
                    />
                    <span className="toggle-track" />
                    <span>{t('quiz.builder.cards')}</span>
                  </label>
                  <p className="muted small toggle-hint">{t('quiz.builder.cards.hint')}</p>
                </div>
                <div className="form-group">
                  <label htmlFor="maxAttempts">{t('quiz.builder.maxAttempts')}</label>
                  <input
                    id="maxAttempts"
                    type="number"
                    min={1}
                    max={100}
                    className={field('maxAttempts') ? 'input is-invalid' : 'input'}
                    placeholder={t('quiz.builder.maxAttempts.unlimited')}
                    value={form.maxAttempts ?? ''}
                    onChange={(e) => set({ maxAttempts: e.target.value === '' ? null : parseInt(e.target.value, 10) })}
                  />
                  <FieldError error={field('maxAttempts')} />
                  <p className="muted small">{t('quiz.builder.maxAttempts.hint')}</p>
                </div>
              </div>
            </section>
          </aside>

          <div className="builder-main">
            <div className="section-title">
              <h2>{t('quiz.builder.questions')}</h2>
              <span className="muted small" aria-live="polite">
                {tp('plural.questions', form.questions.length)}
              </span>
            </div>

            <WordQuestions
              open={!quizId}
              unmarked={S.unmarkedQuestions(form)}
              onAdd={(questions, title) => {
                setForm((f) => S.addFromFile(f, questions, title))
                // Field errors point at question indexes that may have shifted.
                setErrors((e) => ({ ...e, fields: {} }))
              }}
            />

            <div id="questions">
              {form.questions.map((q, i) => (
                <QuestionEditor
                  key={q.key}
                  question={q}
                  index={i}
                  errors={errors.fields}
                  imageError={imageErrors[q.key]}
                  onImageError={(message) => setImageErrors((m) => ({ ...m, [q.key]: message }))}
                  actions={{
                    change: (patch) => setForm((f) => S.setQuestion(f, i, patch)),
                    changeType: (type) => setForm((f) => S.changeType(f, i, type)),
                    remove: () => {
                      if (q.preview) URL.revokeObjectURL(q.preview)
                      setForm((f) => S.removeQuestion(f, i))
                      // Field errors point at question indexes that just shifted.
                      setErrors((e) => ({ ...e, fields: {} }))
                    },
                    addOption: () => setForm((f) => S.addOption(f, i)),
                    removeOption: (j) => {
                      setForm((f) => S.removeOption(f, i, j))
                      // Answer errors of this question point at indexes that just shifted.
                      const prefix = `questions[${i}].options[`
                      setErrors((e) => ({
                        ...e,
                        fields: Object.fromEntries(Object.entries(e.fields).filter(([k]) => !k.startsWith(prefix))),
                      }))
                    },
                    setCorrect: (j) => setForm((f) => S.setCorrect(f, i, j)),
                    setMatchText: (j, text) => setForm((f) => S.setMatchText(f, i, j, text)),
                    setOptionText: (j, text) => setForm((f) => S.setOptionText(f, i, j, text)),
                  }}
                />
              ))}
            </div>

            {form.questions.length === 0 && (
              <div className="empty-state">
                <p>{t('quiz.builder.noQuestions')}</p>
              </div>
            )}

            <button
              type="button"
              className="btn btn-secondary"
              style={{ marginTop: 16 }}
              onClick={() => setForm((f) => S.addQuestion(f))}
            >
              + {t('quiz.builder.addQuestion')}
            </button>
            <AddQuestions onAdd={(questions) => setForm((f) => S.addQuestions(f, questions))} />
          </div>
        </div>

        <div className="builder-actions">
          <button type="submit" value="save" className="btn btn-secondary" disabled={save.isPending}>
            {t('quiz.builder.save')}
          </button>
          <button
            type="submit"
            value="publish"
            className={`btn btn-primary${save.isPending ? ' is-loading' : ''}`}
            disabled={save.isPending}
          >
            {t('quiz.builder.publish')}
          </button>
          {wrongNumbers.length > 0 && (
            <span className="field-error">{t('quiz.builder.fixQuestions', wrongNumbers.join(', '))}</span>
          )}
          <span className="spacer" />
          <Link className="btn btn-secondary" to="/dashboard">
            {t('common.cancel')}
          </Link>
        </div>
      </form>
    </main>
  )
}
