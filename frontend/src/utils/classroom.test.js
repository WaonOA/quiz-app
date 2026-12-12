import { expect, test } from 'vitest'
import { classroomLink } from './classroom'

test('the share link carries the quiz with its code', () => {
  const params = new URL(classroomLink(4, '123456', 'Тест & co', 'https://quiz.kz')).searchParams
  expect(params.get('url')).toBe('https://quiz.kz/quizzes/4/take?code=123456')
  expect(params.get('title')).toBe('Тест & co')
})
