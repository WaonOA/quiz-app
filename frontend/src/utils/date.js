const KK_MONTHS = [
  'қаңтар',
  'ақпан',
  'наурыз',
  'сәуір',
  'мамыр',
  'маусым',
  'шілде',
  'тамыз',
  'қыркүйек',
  'қазан',
  'қараша',
  'желтоқсан',
]

const pad = (n) => String(n).padStart(2, '0')

/**
 * "1 дек. 2026 г., 10:15" — date and time of a server LocalDateTime (no zone: shown as is).
 * Kazakh is formatted by hand: browsers' kk locale data differ (Chromium prints "2026 М12 1").
 */
export function dateTime(lang, iso) {
  const date = new Date(iso)
  if (lang === 'kk') {
    return `${date.getDate()} ${KK_MONTHS[date.getMonth()]} ${date.getFullYear()}, ${pad(date.getHours())}:${pad(date.getMinutes())}`
  }
  return new Intl.DateTimeFormat(lang, {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date)
}

/** "2 дек." — the day only. */
export function day(lang, iso) {
  const date = new Date(iso)
  if (lang === 'kk') return `${date.getDate()} ${KK_MONTHS[date.getMonth()]}`
  return new Intl.DateTimeFormat(lang, { day: 'numeric', month: 'long' }).format(date)
}
