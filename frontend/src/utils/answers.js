/** True/False answers are system texts shown in the user's language (A is True, B is False). */
export function answerText(t, type, option) {
  if (type === 'TRUE_FALSE') return t(option.letter === 'A' ? 'common.answer.true' : 'common.answer.false')
  return option.text
}

/** "B. Paris" for lettered questions, "True" for True/False. */
export function answerLabel(t, type, option) {
  return type === 'TRUE_FALSE' ? answerText(t, type, option) : `${option.letter}. ${option.text}`
}
