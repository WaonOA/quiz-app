import { describe, expect, test, vi } from 'vitest'
import { createT, format, pluralForm } from './i18n'

describe('format', () => {
  test('fills numbered arguments like MessageFormat', () => {
    expect(format('Question {0} of {1}', [2, 5])).toBe('Question 2 of 5')
  })

  test('fills Bean Validation names from the API args [min, max] or [value]', () => {
    expect(format('max {max} characters', [0, 500])).toBe('max 500 characters')
    expect(format('{min} to {max} answers', [2, 6])).toBe('2 to 6 answers')
    expect(format('at least {value} seconds', [10])).toBe('at least 10 seconds')
  })

  test('keeps a placeholder without an argument', () => {
    expect(format('{0} and {1}', ['a'])).toBe('a and {1}')
  })
})

describe('pluralForm', () => {
  test('Russian has one / few / many', () => {
    expect([1, 2, 5, 11, 21, 22, 25].map((n) => pluralForm('ru', n))).toEqual([
      'one',
      'few',
      'many',
      'many',
      'one',
      'few',
      'many',
    ])
  })

  test('Kazakh and English use one / many', () => {
    expect(pluralForm('kk', 1)).toBe('one')
    expect(pluralForm('kk', 3)).toBe('many')
    expect(pluralForm('en', 2)).toBe('many')
  })
})

describe('createT', () => {
  test('tp picks the plural form and fills the number', () => {
    expect(createT('ru').tp('plural.questions', 3)).toBe('3 вопроса')
    expect(createT('en').tp('plural.questions', 1)).toBe('1 question')
  })

  test('t formats arguments', () => {
    expect(createT('en').t('quiz.take.questionOf', 2, 5)).toBe('Question 2 of 5')
  })

  test('unknown key comes back as the key itself', () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => {})
    expect(createT('en').t('no.such.key')).toBe('no.such.key')
    warn.mockRestore()
  })
})
