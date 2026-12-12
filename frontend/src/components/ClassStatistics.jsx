import { useI18n } from '../i18n/I18nProvider'

const average = (numbers) => Math.round(numbers.reduce((sum, n) => sum + n, 0) / numbers.length)
const percent = (value) => (value === null ? '—' : `${value}%`)

/** Best results of every student in the assignments that have been opened, the best average first. */
export function ClassStatistics({ students, assignments }) {
  const { t } = useI18n()
  const opened = assignments.filter((a) => a.status !== 'UPCOMING')
  if (!students.length || !opened.length) return null

  const rows = students
    .map((s) => {
      const scores = opened.map((a) => a.results.find((r) => r.studentId === s.id)?.scorePercent ?? null)
      const done = scores.filter((score) => score !== null)
      return { ...s, scores, done: done.length, average: done.length ? average(done) : null }
    })
    .sort((a, b) => (b.average ?? -1) - (a.average ?? -1) || b.done - a.done)
  const all = rows.flatMap((r) => r.scores).filter((score) => score !== null)

  return (
    <section className="section">
      <div className="section-title">
        <h2>{t('classes.stats')}</h2>
      </div>
      <div className="stat-strip">
        <div className="stat-block">
          <div className="stat-label">{t('classes.stats.average')}</div>
          <div className="stat-value primary">{percent(all.length ? average(all) : null)}</div>
        </div>
        <div className="stat-block">
          <div className="stat-label">{t('classes.stats.doneRate')}</div>
          <div className="stat-value">{percent(Math.round((all.length * 100) / (rows.length * opened.length)))}</div>
        </div>
        <div className="stat-block">
          <div className="stat-label">{t('classes.stats.students')}</div>
          <div className="stat-value">{rows.length}</div>
        </div>
      </div>
      <div className="table-wrap">
        <table className="table">
          <thead>
            <tr>
              <th scope="col">{t('stats.col.student')}</th>
              {opened.map((a) => (
                <th key={a.id} scope="col">
                  {a.quizTitle}
                </th>
              ))}
              <th scope="col">{t('classes.stats.done')}</th>
              <th scope="col">{t('classes.stats.average')}</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((r) => (
              <tr key={r.id}>
                <td>{r.fullName}</td>
                {r.scores.map((score, i) => (
                  <td key={opened[i].id} className={score === null ? 'muted' : undefined}>
                    {percent(score)}
                  </td>
                ))}
                <td>
                  {r.done} / {opened.length}
                </td>
                <td>
                  <strong>{percent(r.average)}</strong>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  )
}
