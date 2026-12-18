import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api } from '../api/client'
import { useAuth } from '../auth/AuthProvider'
import { QueryStatus } from '../components/QueryStatus'
import { QuizCard } from '../components/QuizCard'
import { useDebounced } from '../hooks/useDebounced'
import { usePageTitle } from '../hooks/usePageTitle'
import { useI18n } from '../i18n/I18nProvider'
import { SetCard } from './CardSetsPage'
import { CatalogFooter } from './DashboardPage'

/** /search?q= — quizzes, card sets and classes the user may open, found by name. */
export function SearchPage() {
  const { t, tp } = useI18n()
  const { user } = useAuth()
  const isTeacher = user?.role === 'TEACHER'
  const [params, setParams] = useSearchParams()
  const [text, setText] = useState(() => params.get('q') ?? '')
  const q = useDebounced(text.trim(), 300)
  usePageTitle(t('search.title'))

  useEffect(() => {
    setParams(q ? { q } : {}, { replace: true })
  }, [q, setParams])

  const ready = q.length >= 2
  const query = useQuery({
    queryKey: ['search', q],
    queryFn: () => api(`/search?q=${encodeURIComponent(q)}`),
    enabled: ready,
    placeholderData: keepPreviousData,
  })
  const data = ready ? query.data : null
  const nothing = data && !data.quizzes.length && !data.cardSets.length && !data.classes.length

  return (
    <main className="container">
      <div className="page-header">
        <div>
          <h1>{t('search.title')}</h1>
        </div>
      </div>
      <input
        className="input search-field"
        type="search"
        aria-label={t('search.label')}
        placeholder={t('search.label')}
        value={text}
        onChange={(e) => setText(e.target.value)}
        autoFocus
      />
      {!ready && <p className="muted">{t('search.hint')}</p>}
      {ready && <QueryStatus query={query} />}
      {nothing && (
        <div className="empty-state">
          <p>{t('search.nothing', q)}</p>
        </div>
      )}
      {data && (
        <>
          <Results id="search-quizzes" title={t('search.quizzes')} items={data.quizzes}>
            {data.quizzes.map((quiz) => (
              <QuizCard
                key={quiz.id}
                quiz={quiz}
                footer={
                  data.myQuizIds.includes(quiz.id) ? (
                    <>
                      <span className="muted small">
                        {t('dashboard.code')} <span className="code-badge">{quiz.joinCode}</span>
                      </span>
                      <Link className="btn btn-secondary btn-sm" to={`/quizzes/${quiz.id}/edit`}>
                        {t('common.edit')}
                      </Link>
                    </>
                  ) : (
                    <CatalogFooter quiz={quiz} isStudent={!isTeacher} />
                  )
                }
              />
            ))}
          </Results>
          <Results id="search-sets" title={t('search.sets')} items={data.cardSets}>
            {data.cardSets.map((s) => (
              <SetCard key={s.id} set={s} progress={s.mine} />
            ))}
          </Results>
          <Results id="search-classes" title={t('search.classes')} items={data.classes}>
            {data.classes.map((c) => (
              <Link key={c.id} className="card class-card" to={isTeacher ? `/classes/${c.id}` : '/classes'}>
                <h3>{c.name}</h3>
                <p className="muted">{isTeacher ? tp('plural.students', c.studentCount) : c.teacherName}</p>
              </Link>
            ))}
          </Results>
        </>
      )}
    </main>
  )
}

function Results({ id, title, items, children }) {
  if (!items.length) return null
  return (
    <section className="section" aria-labelledby={id}>
      <div className="section-title">
        <h2 id={id}>{title}</h2>
      </div>
      <div className="quiz-grid">{children}</div>
    </section>
  )
}
