import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { useAuth } from '../auth/AuthProvider'
import { CodeInput } from '../components/CodeInput'
import { Pager } from '../components/Pager'
import { QuizCard } from '../components/QuizCard'
import { QuizRow } from '../components/QuizRow'
import { useDebounced } from '../hooks/useDebounced'
import { useI18n } from '../i18n/I18nProvider'
import { categoryLabel } from '../utils/category'
import { usePageTitle } from '../hooks/usePageTitle'
import { QueryStatus } from '../components/QueryStatus'

function errorText(t, error) {
  return error instanceof ApiError ? t(error.body.code, ...error.body.args) : t('error.generic.text')
}

export function DashboardPage() {
  const { user } = useAuth()
  const { t } = useI18n()
  const location = useLocation()
  const success = location.state?.success
  const isTeacher = user?.role === 'TEACHER'
  usePageTitle(t('nav.dashboard'))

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

      {!isTeacher && <ReviewReminder />}
      {isTeacher ? <MyQuizzes /> : <JoinBoxes />}
      <LatestQuizzes isStudent={!isTeacher} />
      <PopularQuizzes isStudent={!isTeacher} />
      <Catalog isStudent={!isTeacher} />
    </main>
  )
}

/** Shown only on the days when some mistakes are to be repeated. */
function ReviewReminder() {
  const { t, tp } = useI18n()
  const { data } = useQuery({ queryKey: ['review', 'summary'], queryFn: () => api('/review') })
  if (!data?.due) return null
  return (
    <section className="panel review-reminder">
      <div>
        <h2>{t('review.title')}</h2>
        <p className="muted">{t('review.waiting', tp('plural.questions', data.due))}</p>
      </div>
      <Link className="btn btn-primary" to="/review">
        {t('review.start')}
      </Link>
    </section>
  )
}

function JoinBox({ kind }) {
  const { t } = useI18n()
  const navigate = useNavigate()
  const [code, setCode] = useState('')
  const join = useMutation({
    mutationFn: async (value) =>
      kind === 'join'
        ? `/quizzes/${(await api('/quizzes/join', { method: 'POST', json: { code: value } })).quizId}/take?code=${value}`
        : `/live/${(await api('/live/join', { method: 'POST', json: { pin: value } })).sessionId}/play`,
    onSuccess: (path) => navigate(path),
  })
  const ready = /^[0-9]{6}$/.test(code)

  function submit(e) {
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
        <CodeInput
          value={code}
          onChange={setCode}
          cellLabel={(i) => t(`dashboard.${kind}.digit`, i)}
          onEnter={submit}
        />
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
  const mine = useQuery({ queryKey: ['quizzes', 'mine'], queryFn: () => api('/quizzes/mine') })
  const startLive = useMutation({
    mutationFn: (quizId) => api(`/live?quizId=${quizId}`, { method: 'POST' }),
    onSuccess: (ref) => navigate(`/live/${ref.sessionId}/host`),
  })
  const copy = useMutation({
    mutationFn: (quizId) => api(`/quizzes/${quizId}/copy`, { method: 'POST' }),
    onSuccess: (saved) => navigate(`/quizzes/${saved.id}/edit`, { state: { success: 'quiz.copy.success' } }),
  })
  const queryClient = useQueryClient()
  const remove = useMutation({
    mutationFn: (quizId) => api(`/quizzes/${quizId}`, { method: 'DELETE' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['quizzes'] }),
  })
  const failed = startLive.error ?? copy.error ?? remove.error

  return (
    <section className="section">
      <div className="section-title">
        <h2>{t('dashboard.myQuizzes')}</h2>
      </div>
      {failed && (
        <div className="alert alert-error" role="alert">
          {errorText(t, failed)}
        </div>
      )}
      <QueryStatus query={mine} />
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
        <QuizRow count={mine.data.length}>
          {mine.data.map((quiz) => (
            <QuizCard
              key={quiz.id}
              quiz={quiz}
              tags={
                <span className={`tag ${quiz.status === 'PUBLISHED' ? 'tag-success' : 'tag-draft'}`}>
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
                    <Link className="btn btn-secondary btn-sm" to={`/quizzes/${quiz.id}/print`}>
                      {t('print.button')}
                    </Link>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={copy.isPending}
                      onClick={() => copy.mutate(quiz.id)}
                    >
                      {t('quiz.copy')}
                    </button>
                    <button
                      type="button"
                      className="btn btn-danger-link btn-sm"
                      disabled={remove.isPending}
                      onClick={() => {
                        if (window.confirm(t('quiz.delete.confirm', quiz.title))) remove.mutate(quiz.id)
                      }}
                    >
                      {t('common.delete')}
                    </button>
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
        </QuizRow>
      )}
    </section>
  )
}

const ROW_SIZE = 10

/** A quiz of someone's catalog: its author and, for a student, the way to start it. */
export function CatalogFooter({ quiz, isStudent, hideAuthor = false }) {
  const { t } = useI18n()
  return (
    <>
      {!hideAuthor && (
        <span className="muted small">
          {t('dashboard.catalog.author')} <Link to={`/users/${quiz.authorId}`}>{quiz.authorName}</Link>
        </span>
      )}
      {isStudent && (
        <div className="row">
          {quiz.flashcards && (
            <Link className="btn btn-secondary btn-sm" to={`/quizzes/${quiz.id}/cards`}>
              {t('cards.title')}
            </Link>
          )}
          <Link className="btn btn-primary btn-sm" to={`/quizzes/${quiz.id}/take`}>
            {t('dashboard.catalog.start')}
          </Link>
        </div>
      )}
    </>
  )
}

/** A titled row of catalog quizzes; nothing at all while it is loading or empty. */
function CatalogRow({ title, items, isStudent, meta }) {
  if (!items?.length) return null
  return (
    <section className="section">
      <div className="section-title">
        <h2>{title}</h2>
      </div>
      <QuizRow count={items.length}>
        {items.map((item) => {
          const quiz = item.quiz ?? item
          return (
            <QuizCard
              key={quiz.id}
              quiz={quiz}
              meta={meta?.(item)}
              footer={<CatalogFooter quiz={quiz} isStudent={isStudent} />}
            />
          )
        })}
      </QuizRow>
    </section>
  )
}

function LatestQuizzes({ isStudent }) {
  const { t } = useI18n()
  const { data } = useQuery({
    queryKey: ['quizzes', 'latest'],
    queryFn: () => api(`/quizzes?page=0&size=${ROW_SIZE}`),
  })
  return <CatalogRow title={t('dashboard.latest')} items={data?.items} isStudent={isStudent} />
}

function PopularQuizzes({ isStudent }) {
  const { t, tp } = useI18n()
  const { data } = useQuery({
    queryKey: ['quizzes', 'popular'],
    queryFn: () => api(`/quizzes/popular?limit=${ROW_SIZE}`),
  })
  return (
    <CatalogRow
      title={t('dashboard.popular')}
      items={data}
      isStudent={isStudent}
      meta={(item) => <span>{tp('plural.plays', item.plays)}</span>}
    />
  )
}

const CATALOG_PAGE_SIZE = 12

function Catalog({ isStudent }) {
  const { t, has } = useI18n()
  const [params, setParams] = useSearchParams()
  const selected = params.get('category')
  const categories = useQuery({ queryKey: ['categories'], queryFn: () => api('/categories') })
  const [search, setSearch] = useState('')
  const query = useDebounced(search.trim(), 300)
  // The page belongs to one search + subject; changing either starts again at the first page.
  const filterKey = `${selected ?? ''}|${query}`
  const [paging, setPaging] = useState({ filterKey, page: 0 })
  const page = paging.filterKey === filterKey ? paging.page : 0
  const goTo = (next) => setPaging({ filterKey, page: next })

  const quizzes = useQuery({
    queryKey: ['quizzes', 'catalog', selected, query, page],
    queryFn: () => {
      const params = new URLSearchParams({ page: String(page), size: String(CATALOG_PAGE_SIZE) })
      if (selected) params.set('categoryId', selected)
      if (query) params.set('q', query)
      return api(`/quizzes?${params}`)
    },
    placeholderData: keepPreviousData,
  })
  const shown = quizzes.data?.items
  const totalPages = quizzes.data?.totalPages ?? 0

  const choose = (value) => setParams(value === '' ? {} : { category: value })

  return (
    <section className="section">
      <div className="section-title">
        <h2>{t('dashboard.catalog')}</h2>
        <div className="catalog-filters">
          <input
            className="input"
            type="search"
            value={search}
            placeholder={t('dashboard.catalog.search')}
            aria-label={t('dashboard.catalog.search')}
            onChange={(e) => setSearch(e.target.value)}
          />
          <select
            className="select"
            value={selected ?? ''}
            aria-label={t('dashboard.catalog.category')}
            onChange={(e) => choose(e.target.value)}
          >
            <option value="">{t('dashboard.catalog.all')}</option>
            {categories.data?.map((c) => (
              <option key={c.id} value={String(c.id)}>
                {categoryLabel(t, has, c.code, c.name)}
              </option>
            ))}
          </select>
        </div>
      </div>

      <QueryStatus query={quizzes} />
      {shown && shown.length === 0 && (
        <div className="empty-state">
          <h3>{t('dashboard.catalog.empty.title')}</h3>
          <p>{t('dashboard.catalog.empty.text')}</p>
        </div>
      )}
      {shown && shown.length > 0 && (
        <div className="quiz-grid">
          {shown.map((quiz) => (
            <QuizCard key={quiz.id} quiz={quiz} footer={<CatalogFooter quiz={quiz} isStudent={isStudent} />} />
          ))}
        </div>
      )}
      {shown && shown.length > 0 && (
        <p className="muted small catalog-count">{t('dashboard.catalog.count', quizzes.data.totalItems)}</p>
      )}
      <Pager page={page} totalPages={totalPages} onChange={goTo} />
    </section>
  )
}
