import { useMutation, useQuery } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router'
import { api, ApiError } from '../api/client'
import type { Category, QuizCard as QuizCardData, SessionRef } from '../api/types'
import { useAuth } from '../auth/AuthProvider'
import { CodeInput } from '../components/CodeInput'
import { QuizCard } from '../components/QuizCard'
import { useI18n } from '../i18n/I18nProvider'
import { categoryLabel } from '../utils/category'

function errorText(t: (key: string, ...args: unknown[]) => string, error: unknown): string {
  return error instanceof ApiError ? t(error.body.code, ...error.body.args) : t('error.generic.text')
}

export function DashboardPage() {
  const { user } = useAuth()
  const { t } = useI18n()
  const location = useLocation()
  const success = (location.state as { success?: string } | null)?.success
  const isTeacher = user?.role === 'TEACHER'

  return (
    <main className="container">
      <div className="page-header">
        <div>
          <h1>{t('nav.dashboard')}</h1>
          <p className="muted">{t(isTeacher ? 'dashboard.subtitle.teacher' : 'dashboard.subtitle.student')}</p>
        </div>
        {isTeacher && (
          <Link className="btn btn-primary" to="/quizzes/new">
            + {t('dashboard.createQuiz')}
          </Link>
        )}
      </div>

      {success && (
        <div className="alert alert-success" role="status">
          {t(success)}
        </div>
      )}

      {isTeacher ? <MyQuizzes /> : <JoinBoxes />}
      <Catalog isStudent={!isTeacher} />
    </main>
  )
}

function JoinBox({ kind }: { kind: 'join' | 'live' }) {
  const { t } = useI18n()
  const navigate = useNavigate()
  const [code, setCode] = useState('')
  const join = useMutation({
    mutationFn: async (value: string) =>
      kind === 'join'
        ? `/quizzes/${(await api<{ quizId: number }>('/quizzes/join', { method: 'POST', json: { code: value } })).quizId}/take?code=${value}`
        : `/live/${(await api<SessionRef>('/live/join', { method: 'POST', json: { pin: value } })).sessionId}/play`,
    onSuccess: (path) => navigate(path),
  })
  const ready = /^[0-9]{6}$/.test(code)

  function submit(e?: FormEvent) {
    e?.preventDefault()
    if (ready && !join.isPending) join.mutate(code)
  }

  return (
    <section className={`panel join-box${kind === 'live' ? ' join-live' : ''}`}>
      <div>
        <h2>
          {kind === 'live' && <span className="live-dot" aria-hidden="true" />}
          <span>{t(`dashboard.${kind}.title`)}</span>
        </h2>
        <p className="muted">{t(`dashboard.${kind}.hint`)}</p>
        {join.isError && (
          <div className="field-error" role="alert">
            {errorText(t, join.error)}
          </div>
        )}
      </div>
      <form className="join-form" onSubmit={submit}>
        <CodeInput value={code} onChange={setCode} cellLabel={(i) => t(`dashboard.${kind}.digit`, i)} onEnter={submit} />
        <button type="submit" className={`btn btn-primary${join.isPending ? ' is-loading' : ''}`} disabled={!ready}>
          {t(`dashboard.${kind}.submit`)}
        </button>
      </form>
    </section>
  )
}

function JoinBoxes() {
  return (
    <div className="join-grid">
      <JoinBox kind="join" />
      <JoinBox kind="live" />
    </div>
  )
}

function MyQuizzes() {
  const { t } = useI18n()
  const navigate = useNavigate()
  const mine = useQuery({ queryKey: ['quizzes', 'mine'], queryFn: () => api<QuizCardData[]>('/quizzes/mine') })
  const startLive = useMutation({
    mutationFn: (quizId: number) => api<SessionRef>(`/live?quizId=${quizId}`, { method: 'POST' }),
    onSuccess: (ref) => navigate(`/live/${ref.sessionId}/host`),
  })

  return (
    <section className="section">
      <div className="section-title">
        <h2>{t('dashboard.myQuizzes')}</h2>
      </div>
      {startLive.isError && (
        <div className="alert alert-error" role="alert">
          {errorText(t, startLive.error)}
        </div>
      )}
      {mine.data && mine.data.length === 0 && (
        <div className="empty-state">
          <h3>{t('dashboard.myQuizzes.empty.title')}</h3>
          <p>{t('dashboard.myQuizzes.empty.text')}</p>
          <Link className="btn btn-primary" to="/quizzes/new">
            {t('dashboard.createQuiz')}
          </Link>
        </div>
      )}
      {mine.data && mine.data.length > 0 && (
        <div className="quiz-grid">
          {mine.data.map((quiz) => (
            <QuizCard
              key={quiz.id}
              quiz={quiz}
              tags={
                <span className={`tag${quiz.status === 'PUBLISHED' ? '' : ' tag-draft'}`}>
                  {t(`enum.quizStatus.${quiz.status}`)}
                </span>
              }
              meta={<span>{t(quiz.publicQuiz ? 'quiz.visibility.public' : 'quiz.visibility.private')}</span>}
              footer={
                <>
                  <span className="muted small">
                    <span>{t('dashboard.code')}</span> <span className="code-badge">{quiz.joinCode}</span>
                  </span>
                  <div className="row">
                    <Link className="btn btn-secondary btn-sm" to={`/quizzes/${quiz.id}/edit`}>
                      {t('common.edit')}
                    </Link>
                    <Link className="btn btn-secondary btn-sm" to={`/statistics?quizId=${quiz.id}`}>
                      {t('nav.statistics')}
                    </Link>
                    {quiz.status === 'PUBLISHED' && (
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        disabled={startLive.isPending}
                        onClick={() => startLive.mutate(quiz.id)}
                      >
                        ▶ {t('live.start')}
                      </button>
                    )}
                  </div>
                </>
              }
            />
          ))}
        </div>
      )}
    </section>
  )
}

function Catalog({ isStudent }: { isStudent: boolean }) {
  const { t, has } = useI18n()
  const [params, setParams] = useSearchParams()
  const selected = params.get('category')
  const categories = useQuery({ queryKey: ['categories'], queryFn: () => api<Category[]>('/categories') })
  const quizzes = useQuery({
    queryKey: ['quizzes', 'catalog', selected],
    queryFn: () => api<QuizCardData[]>(selected ? `/quizzes?categoryId=${selected}` : '/quizzes'),
  })

  const choose = (id: number | null) => setParams(id === null ? {} : { category: String(id) })

  return (
    <section className="section">
      <div className="section-title">
        <h2>{t('dashboard.catalog')}</h2>
      </div>
      <div className="chips" style={{ marginBottom: 16 }} data-testid="category-chips">
        <button type="button" className={`chip${selected === null ? ' active' : ''}`} onClick={() => choose(null)}>
          {t('dashboard.catalog.all')}
        </button>
        {categories.data?.map((c) => (
          <button
            key={c.id}
            type="button"
            className={`chip${selected === String(c.id) ? ' active' : ''}`}
            onClick={() => choose(c.id)}
          >
            {categoryLabel(t, has, c.code, c.name)}
          </button>
        ))}
      </div>

      {quizzes.data && quizzes.data.length === 0 && (
        <div className="empty-state">
          <h3>{t('dashboard.catalog.empty.title')}</h3>
          <p>{t('dashboard.catalog.empty.text')}</p>
        </div>
      )}
      {quizzes.data && quizzes.data.length > 0 && (
        <div className="quiz-grid">
          {quizzes.data.map((quiz) => (
            <QuizCard
              key={quiz.id}
              quiz={quiz}
              footer={
                <>
                  <span className="muted small">{t('dashboard.catalog.by', quiz.authorName)}</span>
                  {isStudent && (
                    <Link className="btn btn-primary btn-sm" to={`/quizzes/${quiz.id}/take`}>
                      {t('dashboard.catalog.start')}
                    </Link>
                  )}
                </>
              }
            />
          ))}
        </div>
      )}
    </section>
  )
}
