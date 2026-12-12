import { expect, test } from 'vitest'
import { parseCards } from './importCards'

test('cards are read from any common list, one per line', () => {
  const { cards, skipped } = parseCards(
    'cat\tкот\r\nhot dog - хот-дог\n\nwell-known — известный, знаменитый\nox;бык\nowl = сова\nJVM: virtual machine\nred, красный',
  )
  expect(cards).toEqual([
    { term: 'cat', definition: 'кот' },
    { term: 'hot dog', definition: 'хот-дог' },
    { term: 'well-known', definition: 'известный, знаменитый' },
    { term: 'ox', definition: 'бык' },
    { term: 'owl', definition: 'сова' },
    { term: 'JVM', definition: 'virtual machine' },
    { term: 'red', definition: 'красный' },
  ])
  expect(skipped).toEqual([])
})

test('lines without two sides and too long ones are skipped by number', () => {
  const { cards, skipped } = parseCards(`Animals\ncat - кот\ndog -\n${'x'.repeat(201)} - long`)
  expect(cards).toHaveLength(1)
  expect(skipped).toEqual([1, 3, 4])
})
