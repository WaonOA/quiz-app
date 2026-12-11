import type { Lang } from '../i18n/i18n'

/** "1 дек. 2026 г., 10:15" — date and time of a server LocalDateTime (no zone: shown as is). */
export function dateTime(lang: Lang, iso: string): string {
  return new Intl.DateTimeFormat(lang, {
    day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit',
  }).format(new Date(iso))
}
