import { expect, test } from 'vitest'
import { decodeTable, parseTable, rowsToQuestions } from './importTable'

const types = { 'true / false': 'TRUE_FALSE', matching: 'MATCHING', сопоставление: 'MATCHING', open: 'OPEN' }
const header = ['Question', 'Type', '1', '2', '3', '4', '5', '6', 'Correct', 'Seconds', 'Explanation']

test('quotes, delimiters inside cells and Excel semicolons are read', () => {
  expect(parseTable('﻿a;b\r\n"x;1 ""q""";y, z\r\n\r\n')).toEqual([
    ['a', 'b'],
    ['x;1 "q"', 'y, z'],
  ])
  expect(parseTable('a\tb\n1\t2')).toEqual([
    ['a', 'b'],
    ['1', '2'],
  ])
})

test('the type follows from the correct answers when it is not given', () => {
  const { questions, errors } = rowsToQuestions(
    [
      header,
      ['2+2', '', '3', '4', '', '', '', '', '2', '20', 'Count'],
      ['Primes', '', '2', '4', '5', '', '', '', '1, 3', '', ''],
    ],
    types,
  )
  expect(errors).toEqual([])
  expect(questions[0]).toMatchObject({
    type: 'SINGLE_CHOICE',
    correctIndex: 1,
    timeLimitSeconds: 20,
    explanation: 'Count',
  })
  expect(questions[0].options.map((o) => o.text)).toEqual(['3', '4'])
  expect(questions[1].type).toBe('MULTIPLE_CHOICE')
  expect(questions[1].options.map((o) => o.correct)).toEqual([true, false, true])
  expect(questions[1].timeLimitSeconds).toBe(30)
})

test('pairs, true/false and open questions', () => {
  const { questions, errors } = rowsToQuestions(
    [
      header,
      ['Звуки', 'Сопоставление', 'кот = мяу', 'пёс = гав'],
      ['Sky is blue', 'True / False', '', '', '', '', '', '', '1'],
      ['Why?', 'open'],
    ],
    types,
  )
  expect(errors).toEqual([])
  expect(questions[0].options.map((o) => [o.text, o.matchText])).toEqual([
    ['кот', 'мяу'],
    ['пёс', 'гав'],
  ])
  expect(questions[1]).toMatchObject({ correctIndex: 0 })
  expect(questions[2].options).toEqual([])
})

test('bad rows are reported with their number', () => {
  const { questions, errors } = rowsToQuestions(
    [
      header,
      ['', '', 'a', 'b'],
      ['q', 'essay', 'a', 'b'],
      ['q', '', 'a'],
      ['q', '', 'a', 'b', '', '', '', '', '3'],
      ['q', 'matching', 'a = 1', 'b'],
    ],
    types,
  )
  expect(questions).toEqual([])
  expect(errors.map((e) => [e.code.split('.').at(-1), e.args[0]])).toEqual([
    ['text', 2],
    ['type', 3],
    ['answers', 4],
    ['correct', 5],
    ['pair', 6],
  ])
})

test('a file saved by Russian Excel is decoded', () => {
  expect(decodeTable(new Uint8Array([0xc4, 0xe0]))).toBe('Да')
  expect(decodeTable(new TextEncoder().encode('Да'))).toBe('Да')
})
