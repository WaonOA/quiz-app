import { expect, test } from 'vitest'
import { dateTime } from './date'

// Browsers differ in their Kazakh locale data (Chromium prints "2026 М12 1"), so Kazakh is formatted by hand.
test('Kazakh dates read the same in every browser', () => {
  expect(dateTime('kk', '2026-12-01T10:15:00')).toBe('1 желтоқсан 2026, 10:15')
  expect(dateTime('kk', '2026-03-09T08:05:00')).toBe('9 наурыз 2026, 08:05')
})

test('Russian and English keep the short month', () => {
  expect(dateTime('en', '2026-12-01T10:15:00')).toMatch(/Dec/)
  expect(dateTime('ru', '2026-12-01T10:15:00')).toMatch(/дек/)
})
