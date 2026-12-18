import { expect, test } from 'vitest'
import { buildSheet, sheetLines } from './printSheet'

const option = (text, correct = false, matchText = null) => ({ text, correct, matchText })
const form = {
  title: 'Geo',
  description: 'Capitals',
  questions: [
    { id: 1, type: 'SINGLE_CHOICE', text: 'Capital of France?', options: [option('Rome'), option('Paris', true)] },
    {
      id: 2,
      type: 'MULTIPLE_CHOICE',
      text: 'Seas?',
      options: [option('Black', true), option('Alps'), option('Red', true)],
    },
    { id: 3, type: 'TRUE_FALSE', text: 'Earth is flat.', options: [option('True'), option('False', true)] },
    { id: 4, type: 'FILL_BLANK', text: 'Capital of Italy', options: [option('Rome', true), option('Roma', true)] },
    { id: 5, type: 'ORDERING', text: 'Smallest first', options: [option('one'), option('two'), option('three')] },
    {
      id: 6,
      type: 'MATCHING',
      text: 'Match',
      options: [option('cat', false, 'meow'), option('dog', false, 'woof'), option('cow', false, 'moo')],
    },
    { id: 7, type: 'SLIDE', text: 'Read this', explanation: 'Some theory', options: [] },
    { id: 8, type: 'OPEN', text: 'Why?', options: [] },
    { id: 9, type: 'POLL', text: 'Liked it?', options: [option('Yes'), option('No')] },
  ],
}

test('questions are numbered without slides and every kind gets its key', () => {
  const { items } = buildSheet(form)
  expect(items.map((i) => i.number)).toEqual([1, 2, 3, 4, 5, 6, null, 7, 8])
  expect(items[0].choices.map((c) => `${c.label}) ${c.text}`)).toEqual(['A) Rome', 'B) Paris'])
  expect(items[0].key).toEqual(['B'])
  expect(items[1].key).toEqual(['A', 'C'])
  expect(items[2].key).toEqual(['B'])
  expect(items[3].key).toEqual(['Rome / Roma'])
  expect(items[7].key).toBeNull()
  expect(items[8].key).toBeNull()
})

test('ordering and matching are mixed on paper, the same way every time, and the key undoes it', () => {
  const sheet = buildSheet(form)
  expect(buildSheet(form)).toEqual(sheet)
  const order = sheet.items[4]
  expect(order.choices.map((c) => c.text)).not.toEqual(['one', 'two', 'three'])
  const byLabel = Object.fromEntries(order.choices.map((c) => [c.label, c.text]))
  expect(order.key.map((label) => byLabel[label])).toEqual(['one', 'two', 'three'])

  const match = sheet.items[5]
  expect(match.left.map((l) => `${l.label}) ${l.text}`)).toEqual(['1) cat', '2) dog', '3) cow'])
  expect(match.right.map((r) => r.text)).not.toEqual(['meow', 'woof', 'moo'])
  const sound = Object.fromEntries(match.right.map((r) => [r.label, r.text]))
  expect(match.key.map((pair) => pair.split(' – '))).toEqual([
    ['1', Object.keys(sound).find((l) => sound[l] === 'meow')],
    ['2', Object.keys(sound).find((l) => sound[l] === 'woof')],
    ['3', Object.keys(sound).find((l) => sound[l] === 'moo')],
  ])
})

test('the lines have a header, the questions and, only when asked, the key on a new page', () => {
  const t = (key, ...args) => [key, ...args].join(':')
  const lines = sheetLines(buildSheet(form), t, true)
  const texts = lines.map((l) => l.text)
  expect(lines[0]).toMatchObject({ text: 'Geo', style: 'title' })
  expect(texts).toContain('3. Earth is flat.')
  expect(texts).toContain('A) common.answer.true')
  expect(texts).toContain('2. Seas? print.chooseMany')
  expect(texts).toContain('Read this')
  const key = lines.findIndex((l) => l.pageBreak)
  expect(lines[key].text).toBe('print.key: Geo')
  expect(texts.slice(key)).toEqual(
    expect.arrayContaining(['1. B', '2. A, C', '4. Rome / Roma', '7. print.open', '8. print.poll']),
  )
  expect(sheetLines(buildSheet(form), t, false).some((l) => l.pageBreak)).toBe(false)
})
