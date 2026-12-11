import type { TP } from '../i18n/i18n'

/** 75 → "1:15", 3725 → "1:02:05" (like the backend's Durations.clock). */
export function clock(seconds: number): string {
  const s = Math.max(0, Math.floor(seconds))
  const h = Math.floor(s / 3600)
  const m = Math.floor((s % 3600) / 60)
  const sec = String(s % 60).padStart(2, '0')
  return h > 0 ? `${h}:${String(m).padStart(2, '0')}:${sec}` : `${m}:${sec}`
}

/** "45 sec" under a minute, otherwise rounded minutes (like the backend's Plural.duration). */
export function durationText(tp: TP, seconds: number): string {
  return seconds < 60 ? tp('plural.seconds', seconds) : tp('plural.minutes', Math.round(seconds / 60))
}
