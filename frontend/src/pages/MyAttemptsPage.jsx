import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api } from '../api/client'
import { PeriodSelect, toPeriod } from '../components/PeriodSelect'
import { useI18n } from '../i18n/I18nProvider'
import { categoryLabel } from '../utils/category'
import { dateTime } from '../utils/date'
import { clock } from '../utils/duration'

export function MyAttemptsPage() {
    const { t, has, lang } = useI18n()
    const [params, setParams] = useSearchParams()
    const q = params.get('q') ?? ''
    const period = toPeriod(params.get('period'))
    const [search, setSearch] = useState(q)
    const query = useQuery({
        queryKey: ['attempts', q, period],
        queryFn: () => api(`/attempts?${new URLSearchParams({ ...(q ? { q } : {}), period })}`),
        placeholderData: keepPreviousData,
    })

    const apply = (next) => {
        const merged = { q: next.q ?? q, period: next.period ?? period }
        setParams({
            ...(merged.q ? { q: merged.q } : {}),
            ...(merged.period !== 'ALL' ? { period: merged.period } : {}),
        })
    }

    function submit(e) {
        e.preventDefault()
        apply({ q: search.trim() })
    }

    const data = query.data
    return (
        <main className="container">
            <div className="page-header">
                <div>
                    <h1>{t('nav.attempts')}</h1>
                    <p className="muted">{t('attempts.subtitle')}</p>
                </div>
                {data && data.totalAttempts > 0 && (
                    <Link className="btn btn-primary" to="/dashboard">
                        {t('attempts.browse')}
                    </Link>
                )}
            </div>

            {data && data.totalAttempts === 0 && !q && period === 'ALL' && (
                <div className="empty-state">
                    <h3>{t('attempts.empty.title')}</h3>
                    <p>{t('attempts.empty.text')}</p>
                    <Link className="btn btn-primary" to="/dashboard">
                        {t('attempts.browse')}
                    </Link>
                </div>
            )}

            {data && (data.totalAttempts > 0 || q || period !== 'ALL') && (
                <>
                    <div className="stat-strip">
                        <div className="stat-block">
                            <div className="stat-label">{t('attempts.total')}</div>
                            <div className="stat-value">{data.totalAttempts}</div>
                        </div>
                        <div className="stat-block">
                            <div className="stat-label">{t('attempts.average')}</div>
                            <div className="stat-value">{data.averageScore}%</div>
                        </div>
                        <div className="stat-block">
                            <div className="stat-label">{t('attempts.best')}</div>
                            <div className="stat-value primary">{data.bestScore}%</div>
                        </div>
                    </div>

                    <div className="section-title list-head">
                        <h2>{t('attempts.all')}</h2>
                        <form className="catalog-filters" onSubmit={submit} role="search">
                            <label htmlFor="q" className="visually-hidden">
                                {t('common.search')}
                            </label>
                            <input
                                className="input"
                                id="q"
                                type="search"
                                value={search}
                                placeholder={t('attempts.search.placeholder')}
                                onChange={(e) => setSearch(e.target.value)}
                            />
                            <label htmlFor="period" className="visually-hidden">
                                {t('attempts.date')}
                            </label>
                            <PeriodSelect id="period" value={period} onChange={(p) => apply({ period: p })} />
                        </form>
                    </div>

                    {data.rows.length === 0 ? (
                        <div className="empty-state">
                            <h3>{t('attempts.nothingFound.title')}</h3>
                            <p>{t('attempts.nothingFound.text')}</p>
                            <Link className="btn btn-secondary" to="/attempts" onClick={() => setSearch('')}>
                                {t('common.resetFilters')}
                            </Link>
                        </div>
                    ) : (
                        <div className="table-wrap">
                            <table className="table">
                                <thead>
                                    <tr>
                                        <th scope="col">{t('attempts.col.quiz')}</th>
                                        <th scope="col">{t('attempts.col.category')}</th>
                                        <th scope="col">{t('attempts.col.date')}</th>
                                        <th scope="col" className="num">
                                            {t('attempts.col.score')}
                                        </th>
                                        <th scope="col" className="num">
                                            {t('attempts.col.time')}
                                        </th>
                                        <th scope="col">
                                            <span className="visually-hidden">{t('common.actions')}</span>
                                        </th>
                                    </tr>
                                </thead>
                                <tbody>
                                    {data.rows.map((row) => (
                                        <tr key={row.attemptId}>
                                            <td>
                                                <strong>{row.quizTitle}</strong>{' '}
                                                {row.live && <span className="tag tag-live">{t('common.live')}</span>}
                                            </td>
                                            <td>
                                                <span className="tag">
                                                    {categoryLabel(t, has, row.categoryCode, row.categoryName)}
                                                </span>
                                            </td>
                                            <td className="muted nowrap">{dateTime(lang, row.finishedAt)}</td>
                                            <td className="num">
                                                <strong>{row.scorePercent}%</strong>
                                            </td>
                                            <td className="num">{clock(row.timeSpentSeconds)}</td>
                                            <td className="num">
                                                <Link
                                                    className="btn btn-secondary btn-sm"
                                                    to={`/attempts/${row.attemptId}`}
                                                >
                                                    {t('common.view')}
                                                </Link>
                                            </td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        </div>
                    )}
                </>
            )}
        </main>
    )
}
