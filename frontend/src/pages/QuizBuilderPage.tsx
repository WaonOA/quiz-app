import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { api } from '../api/client'
import { saveQuiz } from '../api/saveQuiz'
import type { Category, QuizCard, QuizEdit, QuizForm, SessionRef } from '../api/types'
import { QuestionEditor } from '../builder/QuestionEditor'
import * as S from '../builder/quizFormState'
import { FieldError, GeneralErrors } from '../components/FieldError'
import { NO_ERRORS, toFormErrors, type FormErrors } from '../components/formErrors'
import { useI18n } from '../i18n/I18nProvider'
import { categoryLabel } from '../utils/category'
import { ErrorPage } from './ErrorPage'
import { ApiError } from '../api/client'

export function QuizBuilderPage() {
  const { id } = useParams()
  const quizId = id ? Number(id) : undefined
  const loaded = useQuery({
    queryKey: ['quiz-form', quizId ?? 'new'],
    queryFn: async (): Promise<{ quiz: QuizCard | null; form: QuizForm }> =>
      quizId
        ? await api<QuizEdit>(`/quizzes/${quizId}/edit`)
        : { quiz: null, form: await api<QuizForm>('/quizzes/new-form') },
    gcTime: 0,
  })

  if (loaded.error instanceof ApiError && (loaded.error.status === 403 || loaded.error.status === 404)) {
    return <ErrorPage status={loaded.error.status} />
  }
  if (!loaded.data) return null
  return <Builder key={quizId ?? 'new'} quizId={quizId} quiz={loaded.data.quiz} initial={loaded.data.form} />
}

function Builder({ quizId, quiz, initial }: { quizId?: number; quiz: QuizCard | null; initial: QuizForm }) {
  const { t, tp, has } = useI18n()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [form, setForm] = useState<S.DraftForm>(() => S.toDraft(initial))
  const [errors, setErrors] = useState<FormErrors>(NO_ERRORS)
  const [imageErrors, setImageErrors] = useState<Record<number, string | undefined>>({})
  const categories = useQuery({ queryKey: ['categories'], queryFn: () => api<Category[]>('/categories') })

  // Free the image previews when leaving the page.
  useEffect(
    () => () => form.questions.forEach((q) => q.preview && URL.revokeObjectURL(q.preview)),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [],
  )

  const save = useMutation({
    mutationFn: (publish: boolean) => {
      const images = new Map<number, File>()
      form.questions.forEach((q, i) => q.file && images.set(i, q.file))
      return saveQuiz(S.toForm(form), images, { id: quizId, publish })
    },
    onSuccess: async (_saved, publish) => {
      await queryClient.invalidateQueries({ queryKey: ['quizzes'] })
      navigate('/dashboard', { state: { success: publish ? 'quiz.builder.published' : 'quiz.builder.saved' } })
    },
    onError: (error) => {
      setErrors(toFormErrors(error))
      window.scrollTo?.({ top: 0, behavior: 'smooth' })
    },
  })

  const startLive = useMutation({
    mutationFn: () => api<SessionRef>(`/live?quizId=${quizId}`, { method: 'POST' }),
    onSuccess: (ref) => navigate(`/live/${ref.sessionId}/host`),
  })

  function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const submitter = (e.nativeEvent as SubmitEvent).submitter as HTMLButtonElement | null
    if (!save.isPending) save.mutate(submitter?.value === 'publish')
  }

  const set = (patch: Partial<S.DraftForm>) => setForm((f) => ({ ...f, ...patch }))
  const field = (name: string) => errors.fields[name]
  const published = quiz?.status === 'PUBLISHED'

  return (
    <main className="container container-narrow">
      <div className="page-header">
        <div>
          <Link className="small" to="/dashboard">
            ← {t('common.backToDashboard')}
          </Link>
          <h1>{t(quizId ? 'quiz.builder.edit' : 'quiz.builder.create')}</h1>
        </div>
        {published && (
          <button type="button" className="btn btn-primary" disabled={startLive.isPending} onClick={() => startLive.mutate()}>
            ▶ {t('live.start')}
          </button>
        )}
      </div>

      <form id="quiz-form" noValidate onSubmit={submit}>
        <GeneralErrors errors={errors} />

        {quiz && (
          <section className="panel join-code-box" style={{ marginBottom: 16 }}>
            <span className="muted">{t('quiz.builder.joinCode')}</span>
            <span className="code-badge">{quiz.joinCode}</span>
            <span className={`tag${published ? '' : ' tag-draft'}`}>{t(`enum.quizStatus.${quiz.status}`)}</span>
            <span className="muted small">
              {t(published ? 'quiz.builder.joinCode.published' : 'quiz.builder.joinCode.draft')}
            </span>
          </section>
        )}

        <section className="card">
          <h2>{t('quiz.builder.details')}</h2>
          <div className="builder-details">
            <div className="form-group full">
              <label htmlFor="title">{t('quiz.builder.title')}</label>
              <input id="title" className={`input${field('title') ? ' is-invalid' : ''}`} maxLength={150}
                placeholder={t('quiz.builder.title.placeholder')} value={form.title}
                onChange={(e) => set({ title: e.target.value })} />
              <FieldError error={field('title')} />
            </div>
            <div className="form-group full">
              <label htmlFor="description">{t('quiz.builder.description')}</label>
              <textarea id="description" className={`textarea${field('description') ? ' is-invalid' : ''}`}
                maxLength={1000} placeholder={t('quiz.builder.description.placeholder')} value={form.description}
                onChange={(e) => set({ description: e.target.value })} />
              <FieldError error={field('description')} />
            </div>
            <div className="form-group">
              <label htmlFor="categoryId">{t('quiz.builder.category')}</label>
              <select id="categoryId" className={`select${field('categoryId') ? ' is-invalid' : ''}`}
                value={form.categoryId ?? ''}
                onChange={(e) => set({ categoryId: e.target.value ? Number(e.target.value) : null })}>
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
                <input type="checkbox" checked={form.publicQuiz} onChange={(e) => set({ publicQuiz: e.target.checked })} />
                <span className="toggle-track" />
                <span>
                  <span>{t('quiz.visibility.public')}</span>{' '}
                  <span className="muted small">{t('quiz.builder.visibility.hint')}</span>
                </span>
              </label>
            </div>
          </div>
        </section>

        <div className="section-title section">
          <h2>{t('quiz.builder.questions')}</h2>
          <span className="muted small" aria-live="polite">
            {tp('plural.questions', form.questions.length)}
          </span>
        </div>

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
                removeOption: (j) => setForm((f) => S.removeOption(f, i, j)),
                setCorrect: (j) => setForm((f) => S.setCorrect(f, i, j)),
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

        <button type="button" className="btn btn-secondary" style={{ marginTop: 16 }}
          onClick={() => setForm((f) => S.addQuestion(f))}>
          + {t('quiz.builder.addQuestion')}
        </button>

        <div className="builder-actions">
          <button type="submit" value="save" className="btn btn-secondary" disabled={save.isPending}>
            {t('quiz.builder.save')}
          </button>
          <button type="submit" value="publish" className={`btn btn-primary${save.isPending ? ' is-loading' : ''}`}
            disabled={save.isPending}>
            {t('quiz.builder.publish')}
          </button>
          <span className="spacer" />
          <Link className="btn btn-secondary" to="/dashboard">
            {t('common.cancel')}
          </Link>
        </div>
      </form>
    </main>
  )
}
