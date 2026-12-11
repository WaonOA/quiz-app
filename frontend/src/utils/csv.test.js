import { expect, test } from 'vitest'
import { toCsv } from './csv'

test('cells with commas, quotes or line breaks are quoted', () => {
  expect(
    toCsv([
      ['Name', 'Note'],
      ['Dana, A.', 'said "hi"\nbye'],
    ]),
  ).toBe('﻿Name,Note\r\n"Dana, A.","said ""hi""\nbye"\r\n')
})

test('numbers stay plain and formula-looking text cannot run in a spreadsheet', () => {
  expect(toCsv([[1, '=SUM(A1)', '+7', '-x', '@me', 'Әсем']])).toBe("﻿1,'=SUM(A1),'+7,'-x,'@me,Әсем\r\n")
})
