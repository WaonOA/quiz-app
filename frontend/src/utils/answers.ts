import type { OptionView, QuestionType } from '../api/types'

/** True/False answers are system texts shown in the user's language (A is True, B is False). */
export function answerText(t: (key: string) => string, type: QuestionType, option: OptionView): string {
  if (type === 'TRUE_FALSE') return t(option.letter === 'A' ? 'common.answer.true' : 'common.answer.false')
  return option.text
}

/** "B. Paris" for lettered questions, "True" for True/False. */
export function answerLabel(t: (key: string) => string, type: QuestionType, option: OptionView): string {
  return type === 'TRUE_FALSE' ? answerText(t, type, option) : `${option.letter}. ${option.text}`
}
