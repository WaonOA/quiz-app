import { useI18n } from '../i18n/I18nProvider'

/** How often a student left the page during an attempt; nothing when they never did. `full` writes it out. */
export function LeftPageTag({ count, full = false }) {
  const { t } = useI18n()
  if (!count) return null
  const label = t('report.leftPage', count)
  if (full)
    return (
      <span className="tag tag-hard">
        <span aria-hidden="true">⚠ </span>
        <span>{label}</span>
      </span>
    )
  return (
    <span className="tag tag-hard" title={label}>
      <span aria-hidden="true">⚠ {count}</span>
      <span className="visually-hidden">{label}</span>
    </span>
  )
}
