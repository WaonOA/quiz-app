import { expect, test } from 'vitest'
import { createT } from '../i18n/i18n'
import { clock, durationText } from './duration'

test('clock formats like the site', () => {
  expect(clock(0)).toBe('0:00')
  expect(clock(75)).toBe('1:15')
  expect(clock(3725)).toBe('1:02:05')
})

test('durationText uses seconds under a minute and rounded minutes above', () => {
  const { tp } = createT('en')
  expect(durationText(tp, 45)).toBe('45 sec')
  expect(durationText(tp, 150)).toBe('3 min')
})
