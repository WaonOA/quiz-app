import type { StatsPeriod } from '../api/types'
import { useI18n } from '../i18n/I18nProvider'

export const PERIODS: StatsPeriod[] = ['WEEK', 'MONTH', 'ALL']

export function PeriodSelect({ id, value, onChange }: { id: string; value: StatsPeriod; onChange: (p: StatsPeriod) => void }) {
  const { t } = useI18n()
  return (
    <select className="select" id={id} value={value} onChange={(e) => onChange(e.target.value as StatsPeriod)}>
      {PERIODS.map((p) => (
        <option key={p} value={p}>
          {t(`enum.period.${p}`)}
        </option>
      ))}
    </select>
  )
}

export function toPeriod(value: string | null): StatsPeriod {
  return PERIODS.includes(value as StatsPeriod) ? (value as StatsPeriod) : 'ALL'
}
