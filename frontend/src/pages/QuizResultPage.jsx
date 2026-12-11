import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { useI18n } from '../i18n/I18nProvider'
import { answerLabel } from '../utils/answers'
import { categoryLabel } from '../utils/category'
import { clock } from '../utils/duration'
import { ErrorPage } from './ErrorPage'

export function QuizResultPage() {
    const { id } = useParams()
    const { t, has } = useI18n()
    const query = useQuery({ queryKey: ['attempt', id], queryFn: () => api(`/attempts/${id}`) })

    if (query.error instanceof ApiError) {
        if (query.error.status === 403 || query.error.status === 404) return <ErrorPage status={query.error.status} />
        return <ErrorPage status={500} />
    }
    const result = query.data
    if (!result) return null

    const total = result.correctCount + result.incorrectCount
    const list = (answers, type) => answers.map((o) => answerLabel(t, type, o)).join(', ')

    return (
        <main className="container">
            <div className="page-header">
                <div>
                    <h1>{t('result.title')}</h1>
                    <p className="muted">
                        {result.quizTitle} · {categoryLabel(t, has, result.categoryCode, result.categoryName)}
                        {result.live && <span className="tag tag-live">{t('common.live')}</span>}
                    </p>
                </div>
                <span className="status-correct">{t('result.completed')}</span>
            </div>

            <div className="result-layout">
                <aside className="result-aside">
                    <div className="muted small">{t('result.yourScore')}</div>
                    <div className="result-score">{result.scorePercent}%</div>
                    <p className="muted small">{t('result.ofCorrect', result.correctCount, total)}</p>
                    <dl className="result-facts">
                        <div>
                            <dt>{t('result.correct')}</dt>
                            <dd>{result.correctCount}</dd>
                        </div>
                        <div>
                            <dt>{t('result.incorrect')}</dt>
                            <dd>{result.incorrectCount}</dd>
                        </div>
                        <div>
                            <dt>{t('result.timeSpent')}</dt>
                            <dd>{clock(result.timeSpentSeconds)}</dd>
                        </div>
                    </dl>
                    <Link className="btn btn-primary btn-block" to={`/quizzes/${result.quizId}/take`}>
                        {t('result.retry')}
                    </Link>
                    <Link className="btn btn-secondary btn-block" to="/dashboard">
                        {t('common.backToDashboard')}
                    </Link>
                    <p className="muted small">{t('result.saved')}</p>
                </aside>

                <section className="result-review">
                    <h2>{t('result.review')}</h2>
                    <div className="table-wrap">
                        <table className="table">
                            <thead>
                                <tr>
                                    <th colSpan={2}>{t('result.col.question')}</th>
                                    <th>{t('result.col.answer')}</th>
                                    <th>{t('result.col.result')}</th>
                                </tr>
                            </thead>
                            <tbody>
                                {result.items.map((item) => (
                                    <tr key={item.number}>
                                        <td className="muted review-num">{String(item.number).padStart(2, '0')}</td>
                                        <td>
                                            {item.imageUrl && (
                                                <img
                                                    className="review-thumb"
                                                    src={item.imageUrl}
                                                    alt={t('quiz.take.imageAlt')}
                                                />
                                            )}
                                            <span>{item.questionText}</span>
                                        </td>
                                        <td>
                                            {item.selectedAnswers.length === 0 ? (
                                                <span className="status-incorrect">{t('result.noAnswer')}</span>
                                            ) : (
                                                <span>{list(item.selectedAnswers, item.type)}</span>
                                            )}
                                            {!item.correct && (
                                                <div className="muted small">
                                                    {t(
                                                        item.correctAnswers.length > 1
                                                            ? 'result.correctAnswers'
                                                            : 'result.correctAnswer',
                                                    )}{' '}
                                                    <span>{list(item.correctAnswers, item.type)}</span>
                                                </div>
                                            )}
                                        </td>
                                        <td className={item.correct ? 'status-correct' : 'muted'}>
                                            {t(item.correct ? 'result.status.correct' : 'result.status.incorrect')}
                                        </td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                    </div>
                </section>
            </div>
        </main>
    )
}
