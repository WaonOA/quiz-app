import { api } from './client'
import type { QuizForm, QuizSaved } from './types'

/**
 * Saves a quiz as one multipart request: part "quiz" is the JSON form, files are "image-<question index>".
 * POST /quizzes for a new quiz, PUT /quizzes/{id} for an existing one.
 */
export function saveQuiz(
  form: QuizForm,
  images: Map<number, File>,
  opts: { id?: number; publish: boolean },
): Promise<QuizSaved> {
  const body = new FormData()
  body.append('quiz', new Blob([JSON.stringify(form)], { type: 'application/json' }))
  images.forEach((file, index) => body.append(`image-${index}`, file))
  const path = opts.id ? `/quizzes/${opts.id}` : '/quizzes'
  return api<QuizSaved>(`${path}?publish=${opts.publish}`, { method: opts.id ? 'PUT' : 'POST', body })
}
