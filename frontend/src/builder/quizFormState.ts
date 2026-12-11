import type { AnswerOptionForm, QuestionForm, QuestionType, QuizForm } from '../api/types'

export const MIN_OPTIONS = 2
export const MAX_OPTIONS = 6
const DEFAULT_OPTIONS = 4
/** Stored texts of true/false answers; the page shows them translated. */
export const TRUE_FALSE_TEXTS = ['True', 'False']

/** A question while it is being edited: plus a stable key for React and a picked image file. */
export interface DraftQuestion extends QuestionForm {
  key: number
  file?: File | null
  /** Object URL of the picked file for the preview. */
  preview?: string | null
}

export interface DraftForm extends Omit<QuizForm, 'questions'> {
  questions: DraftQuestion[]
}

let nextKey = 1
const key = () => nextKey++

const blankOption = (): AnswerOptionForm => ({ id: null, text: '', correct: false })

export function emptyForm(): DraftForm {
  return { title: '', description: '', categoryId: null, publicQuiz: true, questions: [] }
}

/** Form from the server → draft (keys added, markers made consistent). */
export function toDraft(form: QuizForm): DraftForm {
  return {
    ...form,
    description: form.description ?? '',
    questions: (form.questions ?? []).map((q) => ({
      ...q,
      text: q.text ?? '',
      removeImage: false,
      options: q.options.map((o) => ({ ...o, text: o.text ?? '' })),
      key: key(),
    })),
  }
}

/** Draft → JSON part of the multipart request (client-only fields removed). */
export function toForm(draft: DraftForm): QuizForm {
  return {
    ...draft,
    questions: draft.questions.map((q) => ({
      id: q.id ?? null,
      type: q.type,
      text: q.text,
      timeLimitSeconds: q.timeLimitSeconds,
      correctIndex: q.type === 'MULTIPLE_CHOICE' ? null : q.correctIndex,
      options: q.options.map((o, j) => ({
        id: o.id ?? null,
        text: o.text,
        correct: q.type === 'MULTIPLE_CHOICE' ? o.correct : j === q.correctIndex,
      })),
      imageUrl: q.imageUrl ?? null,
      removeImage: q.removeImage,
    })),
  }
}

function updateQuestion(form: DraftForm, i: number, change: (q: DraftQuestion) => DraftQuestion): DraftForm {
  return { ...form, questions: form.questions.map((q, k) => (k === i ? change(q) : q)) }
}

export function addQuestion(form: DraftForm): DraftForm {
  const question: DraftQuestion = {
    key: key(),
    id: null,
    type: 'SINGLE_CHOICE',
    text: '',
    timeLimitSeconds: 30,
    correctIndex: 0,
    options: Array.from({ length: DEFAULT_OPTIONS }, blankOption),
    imageUrl: null,
    removeImage: false,
  }
  return { ...form, questions: [...form.questions, question] }
}

export function removeQuestion(form: DraftForm, i: number): DraftForm {
  return { ...form, questions: form.questions.filter((_, k) => k !== i) }
}

/** Rebuilds a question for its new type, keeping as much input as possible (like quiz-builder.js). */
export function changeType(form: DraftForm, i: number, type: QuestionType): DraftForm {
  return updateQuestion(form, i, (q) => {
    const checked = q.options.map((o, j) => (q.type === 'MULTIPLE_CHOICE' ? o.correct : j === q.correctIndex))
    const firstChecked = Math.max(0, checked.indexOf(true))
    if (type === 'TRUE_FALSE') {
      const options = TRUE_FALSE_TEXTS.map((text, j) => ({ id: q.options[j]?.id ?? null, text, correct: false }))
      return { ...q, type, options, correctIndex: firstChecked < 2 ? firstChecked : 0 }
    }
    let options = q.options
    if (q.type === 'TRUE_FALSE') {
      options = options.map((o) => ({ ...o, text: '' }))
      while (options.length < DEFAULT_OPTIONS) options = [...options, blankOption()]
    }
    if (type === 'MULTIPLE_CHOICE') {
      return { ...q, type, correctIndex: null, options: options.map((o, j) => ({ ...o, correct: !!checked[j] })) }
    }
    return { ...q, type, correctIndex: firstChecked, options: options.map((o) => ({ ...o, correct: false })) }
  })
}

export function addOption(form: DraftForm, i: number): DraftForm {
  return updateQuestion(form, i, (q) =>
    q.type === 'TRUE_FALSE' || q.options.length >= MAX_OPTIONS ? q : { ...q, options: [...q.options, blankOption()] },
  )
}

export function removeOption(form: DraftForm, i: number, j: number): DraftForm {
  return updateQuestion(form, i, (q) => {
    if (q.type === 'TRUE_FALSE' || q.options.length <= MIN_OPTIONS) return q
    const options = q.options.filter((_, k) => k !== j)
    if (q.type === 'MULTIPLE_CHOICE') return { ...q, options }
    const current = q.correctIndex ?? 0
    const correctIndex = current === j ? 0 : current > j ? current - 1 : current
    return { ...q, options, correctIndex }
  })
}

/** Single / true-false: makes answer j the correct one. Multiple: toggles answer j. */
export function setCorrect(form: DraftForm, i: number, j: number): DraftForm {
  return updateQuestion(form, i, (q) =>
    q.type === 'MULTIPLE_CHOICE'
      ? { ...q, options: q.options.map((o, k) => (k === j ? { ...o, correct: !o.correct } : o)) }
      : { ...q, correctIndex: j },
  )
}

export function setQuestion(form: DraftForm, i: number, patch: Partial<DraftQuestion>): DraftForm {
  return updateQuestion(form, i, (q) => ({ ...q, ...patch }))
}

export function setOptionText(form: DraftForm, i: number, j: number, text: string): DraftForm {
  return updateQuestion(form, i, (q) => ({
    ...q,
    options: q.options.map((o, k) => (k === j ? { ...o, text } : o)),
  }))
}
