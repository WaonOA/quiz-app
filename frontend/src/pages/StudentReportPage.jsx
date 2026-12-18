import { LeftPageTag } from '../components/LeftPageTag'
import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { AttemptReview, AttemptScore } from '../components/AttemptReview'
import { useI18n } from '../i18n/I18nProvider'
import { dateTime } from '../utils/date'
import { ErrorPage } from './ErrorPage'
import { usePageTitle } from '../hooks/usePageTitle'
import { PageStatus } from '../components/QueryStatus'

/** One student's answers, for the author of the quiz. */
export function StudentReportPage() {
  const { id } = useParams()
  const { t, lang } = useI18n()
  const query = useQuery({ queryKey: ['report', id], queryFn: () => api(`/statistics/attempts/${id}`) })

  usePageTitle(query.data?.studentName)

  if (query.error instanceof ApiError) {
    const { status } = query.error
    return <ErrorPage status={status === 403 || status === 404 ? status : 500} />
  }
  const report = query.data
  if (!report) return <PageStatus query={query} />
  const { result } = report

  return (
    <main className="container">
      <div className="page-header">
        <div>
          <h1>{report.studentName}</h1>
          <p className="muted">
            {result.quizTitle} · {dateTime(lang, report.finishedAt)}{' '}
            {result.live && <span className="tag tag-live">{t('common.live')}</span>}{' '}
            <LeftPageTag count={report.leftPageCount} full />
          </p>
        </div>
      </div>
      <div className="result-layout">
        <aside className="result-aside">
          <AttemptScore result={result} title={t('attempts.col.score')} />
          <Link className="btn btn-secondary btn-block" to={`/statistics?quizId=${result.quizId}`}>
            {t('report.back')}
          </Link>
        </aside>
        <AttemptReview items={result.items} answerTitle={t('report.col.answer')} />
      </div>
    </main>
  )
}
