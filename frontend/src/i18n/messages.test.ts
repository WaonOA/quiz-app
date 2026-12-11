import { expect, test } from 'vitest'
import en from './en.json'
import kk from './kk.json'
import ru from './ru.json'

test('all three languages have the same keys', () => {
  const keys = Object.keys(ru).sort()
  expect(Object.keys(kk).sort()).toEqual(keys)
  expect(Object.keys(en).sort()).toEqual(keys)
  expect(keys.length).toBeGreaterThan(300)
})

test('no translation is empty', () => {
  for (const dict of [ru, kk, en] as Record<string, string>[]) {
    for (const [key, value] of Object.entries(dict)) {
      expect(value.trim(), key).not.toBe('')
    }
  }
})
