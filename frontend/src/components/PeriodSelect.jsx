import { useI18n } from '../i18n/I18nProvider'

export const PERIODS = ['WEEK', 'MONTH', 'ALL']

export function PeriodSelect({ id, value, onChange }) {
  const { t } = useI18n()
  return (
    <select className="select" id={id} value={value} onChange={(e) => onChange(e.target.value)}>
      {PERIODS.map((p) => (
        <option key={p} value={p}>
          {t(`enum.period.${p}`)}
        </option>
      ))}
    </select>
  )
}

export function toPeriod(value) {
  return PERIODS.includes(value) ? value : 'ALL'
}
