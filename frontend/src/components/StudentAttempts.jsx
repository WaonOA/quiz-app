import { LeftPageTag } from './LeftPageTag'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api } from '../api/client'
import { useI18n } from '../i18n/I18nProvider'
import { dateTime } from '../utils/date'
import { clock } from '../utils/duration'

/** Every attempt at the quiz; completed ones link to the student's answers. */
export function StudentAttempts({ quizId, period }) {
  const { t, lang } = useI18n()
  const { data } = useQuery({
    queryKey: ['statistics', 'attempts', quizId, period],
    queryFn: () => api(`/statistics/quizzes/${quizId}/attempts?period=${period}`),
    placeholderData: keepPreviousData,
  })
  if (!data) return null

  return (
    <section className="student-attempts">
      <h2>{t('report.attempts')}</h2>
      {data.length === 0 ? (
        <div className="empty-state">
          <p>{t('stats.leaderboard.empty')}</p>
        </div>
      ) : (
        <div className="table-wrap">
          <table className="table">
            <thead>
              <tr>
                <th scope="col">{t('stats.col.student')}</th>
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
              {data.map((a) => (
                <tr key={a.attemptId}>
                  <td>
                    <span>{a.studentName}</span> {a.live && <span className="tag tag-live">{t('common.live')}</span>}{' '}
                    <LeftPageTag count={a.leftPageCount} />
                  </td>
                  <td className="muted nowrap">{dateTime(lang, a.startedAt)}</td>
                  {a.completed ? (
                    <>
                      <td className="num">
                        <strong>{a.scorePercent}%</strong>
                      </td>
                      <td className="num">{clock(a.timeSpentSeconds)}</td>
                      <td className="num">
                        <Link className="btn btn-secondary btn-sm" to={`/statistics/attempts/${a.attemptId}`}>
                          {t('common.view')}
                        </Link>
                      </td>
                    </>
                  ) : (
                    <td className="muted num" colSpan={3}>
                      {t('report.notFinished')}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
