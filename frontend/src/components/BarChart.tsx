import { useI18n } from '../i18n/I18nProvider'

/** Score distribution: CSS bars sized against the largest value (like statistics-chart.js). */
export function BarChart({ values, labels, label }: { values: number[]; labels: string[]; label: string }) {
  const { tp } = useI18n()
  const max = Math.max(1, ...values)
  return (
    <>
      <div className="bar-chart" role="img" aria-label={label}>
        {values.map((value, i) => (
          <div className="bar-col" key={i}>
            <span className="bar-value">{value}</span>
            <div className="bar" title={tp('plural.attempts', value)} style={{ height: `${(value / max) * 85}%` }} />
          </div>
        ))}
      </div>
      <div className="bar-labels">
        {labels.map((l) => (
          <span key={l}>{l}</span>
        ))}
      </div>
    </>
  )
}
