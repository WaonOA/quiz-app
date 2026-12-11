import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { useAuth } from '../auth/AuthProvider'
import { CodeInput } from '../components/CodeInput'
import { QuizCard } from '../components/QuizCard'
import { useI18n } from '../i18n/I18nProvider'
import { categoryLabel } from '../utils/category'

function errorText(t, error) {
    return error instanceof ApiError ? t(error.body.code, ...error.body.args) : t('error.generic.text')
}

export function DashboardPage() {
    const { user } = useAuth()
    const { t } = useI18n()
    const location = useLocation()
    const success = location.state?.success
    const isTeacher = user?.role === 'TEACHER'

    return (
        <main className="container">
            <div className="page-header">
                <div>
                    <h1>{t('nav.dashboard')}</h1>
                    <p className="muted">
                        {t(isTeacher ? 'dashboard.subtitle.teacher' : 'dashboard.subtitle.student')}
                    </p>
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
                <button
                    type="submit"
                    className={`btn btn-primary${join.isPending ? ' is-loading' : ''}`}
                    disabled={!ready}
                >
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
                                <span className={`tag ${quiz.status === 'PUBLISHED' ? 'tag-success' : 'tag-draft'}`}>
                                    {t(`enum.quizStatus.${quiz.status}`)}
                                </span>
                            }
                            meta={
                                <span>{t(quiz.publicQuiz ? 'quiz.visibility.public' : 'quiz.visibility.private')}</span>
                            }
                            footer={
                                <>
                                    <span className="muted small">
                                        <span>{t('dashboard.code')}</span>{' '}
                                        <span className="code-badge">{quiz.joinCode}</span>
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

function Catalog({ isStudent }) {
    const { t, has } = useI18n()
    const [params, setParams] = useSearchParams()
    const selected = params.get('category')
    const categories = useQuery({ queryKey: ['categories'], queryFn: () => api('/categories') })
    const quizzes = useQuery({
        queryKey: ['quizzes', 'catalog', selected],
        queryFn: () => api(selected ? `/quizzes?categoryId=${selected}` : '/quizzes'),
    })

    const [search, setSearch] = useState('')
    const needle = search.trim().toLowerCase()
    const shown = quizzes.data?.filter(
        (q) =>
            !needle || q.title.toLowerCase().includes(needle) || (q.description ?? '').toLowerCase().includes(needle),
    )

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

            {shown && shown.length === 0 && (
                <div className="empty-state">
                    <h3>{t('dashboard.catalog.empty.title')}</h3>
                    <p>{t('dashboard.catalog.empty.text')}</p>
                </div>
            )}
            {shown && shown.length > 0 && (
                <div className="quiz-grid">
                    {shown.map((quiz) => (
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
            {shown && shown.length > 0 && (
                <p className="muted small catalog-count">{t('dashboard.catalog.count', shown.length)}</p>
            )}
        </section>
    )
}
