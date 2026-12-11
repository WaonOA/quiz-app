import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router'
import { api } from '../api/client'
import { BarChart } from '../components/BarChart'
import { PeriodSelect, toPeriod } from '../components/PeriodSelect'
import { useI18n } from '../i18n/I18nProvider'
import { clock } from '../utils/duration'

const BUCKET_LABELS = ['0–20', '21–40', '41–60', '61–80', '81–100']

export function StatisticsPage() {
    const { t, tp } = useI18n()
    const [params, setParams] = useSearchParams()
    const quizId = params.get('quizId')
    const period = toPeriod(params.get('period'))
    const query = useQuery({
        queryKey: ['statistics', quizId, period],
        queryFn: () => api(`/statistics?${new URLSearchParams({ ...(quizId ? { quizId } : {}), period })}`),
        placeholderData: keepPreviousData,
    })

    const apply = (next) => {
        const id = next.quizId ?? quizId
        const p = next.period ?? period
        setParams({ ...(id ? { quizId: id } : {}), ...(p !== 'ALL' ? { period: p } : {}) })
    }

    const stats = query.data
    const selectedTitle = stats?.quizzes?.find((qz) => qz.id === stats.selectedQuizId)?.title
    return (
        <main className="container">
            <div className="page-header">
                <div>
                    <h1>{t('nav.statistics')}</h1>
                    <p className="muted">
                        {selectedTitle ? t('stats.resultsFor', selectedTitle) : t('stats.subtitle')}
                    </p>
                </div>
                {stats && stats.selectedQuizId !== null && (
                    <div className="filters header-filters">
                        <div className="form-group">
                            <label htmlFor="quizId">{t('stats.quiz')}</label>
                            <select
                                className="select"
                                id="quizId"
                                value={stats.selectedQuizId}
                                onChange={(e) => apply({ quizId: e.target.value })}
                            >
                                {stats.quizzes.map((qz) => (
                                    <option key={qz.id} value={qz.id}>
                                        {qz.title}
                                    </option>
                                ))}
                            </select>
                        </div>
                        <div className="form-group">
                            <label htmlFor="period">{t('stats.period')}</label>
                            <PeriodSelect id="period" value={period} onChange={(p) => apply({ period: p })} />
                        </div>
                    </div>
                )}
            </div>

            {stats && stats.selectedQuizId === null && (
                <div className="empty-state">
                    <h3>{t('dashboard.myQuizzes.empty.title')}</h3>
                    <p>{t('stats.empty.text')}</p>
                    <Link className="btn btn-primary" to="/quizzes/new">
                        {t('dashboard.createQuiz')}
                    </Link>
                </div>
            )}

            {stats && stats.selectedQuizId !== null && (
                <>
                    <div className="stat-strip">
                        <div className="stat-block">
                            <div className="stat-label">{t('attempts.average')}</div>
                            <div className="stat-value primary">{stats.averageScore}%</div>
                            <div className="stat-hint">{tp('plural.attempts', stats.completedAttempts)}</div>
                        </div>
                        <div className="stat-block">
                            <div className="stat-label">{t('stats.attempts')}</div>
                            <div className="stat-value">{stats.attempts}</div>
                        </div>
                        <div className="stat-block">
                            <div className="stat-label">{t('stats.completionRate')}</div>
                            <div className="stat-value">{stats.completionRate}%</div>
                            <div className="stat-hint">
                                {t('stats.completedOf', stats.completedAttempts, stats.attempts)}
                            </div>
                        </div>
                    </div>

                    <section className="stats-chart">
                        <h2>{t('stats.distribution')}</h2>
                        <p className="muted small">{t('stats.distribution.hint')}</p>
                        <BarChart values={stats.distribution} labels={BUCKET_LABELS} label={t('stats.distribution')} />
                    </section>

                    <div className="stats-columns">
                        <section>
                            <h2>{t('stats.hardest')}</h2>
                            {stats.hardestQuestions.length === 0 ? (
                                <div className="empty-state">
                                    <p>{t('stats.hardest.empty')}</p>
                                </div>
                            ) : (
                                <div className="table-wrap">
                                    <table className="table">
                                        <thead>
                                            <tr>
                                                <th scope="col">{t('stats.col.question')}</th>
                                                <th scope="col">{t('stats.col.type')}</th>
                                                <th scope="col">{t('stats.col.correct')}</th>
                                            </tr>
                                        </thead>
                                        <tbody>
                                            {stats.hardestQuestions.map((h) => (
                                                <tr key={h.questionId}>
                                                    <td>{h.text}</td>
                                                    <td>
                                                        <span className="tag tag-muted">
                                                            {t(`enum.questionType.${h.type}`)}
                                                        </span>
                                                    </td>
                                                    <td>
                                                        <div className="pct-bar">
                                                            <div className="track">
                                                                <div
                                                                    className="fill"
                                                                    style={{ width: `${h.correctPercent}%` }}
                                                                />
                                                            </div>
                                                            <strong>{h.correctPercent}%</strong>
                                                        </div>
                                                    </td>
                                                </tr>
                                            ))}
                                        </tbody>
                                    </table>
                                </div>
                            )}
                        </section>
                        <section>
                            <h2>{t('stats.leaderboard')}</h2>
                            {stats.leaderboard.length === 0 ? (
                                <div className="empty-state">
                                    <p>{t('stats.leaderboard.empty')}</p>
                                </div>
                            ) : (
                                <div className="table-wrap">
                                    <table className="table">
                                        <thead>
                                            <tr>
                                                <th scope="col">#</th>
                                                <th scope="col">{t('stats.col.student')}</th>
                                                <th scope="col" className="num">
                                                    {t('attempts.best')}
                                                </th>
                                                <th scope="col" className="num">
                                                    {t('attempts.col.time')}
                                                </th>
                                            </tr>
                                        </thead>
                                        <tbody>
                                            {stats.leaderboard.map((r) => (
                                                <tr key={r.studentId}>
                                                    <td>
                                                        <span className={`place${r.place <= 3 ? ' top' : ''}`}>
                                                            {r.place}
                                                        </span>
                                                    </td>
                                                    <td>{r.studentName}</td>
                                                    <td className="num">
                                                        <strong>{r.bestScore}%</strong>
                                                    </td>
                                                    <td className="num">{clock(r.timeSpentSeconds)}</td>
                                                </tr>
                                            ))}
                                        </tbody>
                                    </table>
                                </div>
                            )}
                        </section>
                    </div>
                </>
            )}
        </main>
    )
}
