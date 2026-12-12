/** True/False answers are system texts shown in the user's language (A is True, B is False). */
export function answerText(t, type, option) {
  if (type === 'TRUE_FALSE') return t(option.letter === 'A' ? 'common.answer.true' : 'common.answer.false')
  return option.text
}

/** "B. Paris" for lettered questions, "True" for True/False. */
export function answerLabel(t, type, option) {
  return type === 'TRUE_FALSE' ? answerText(t, type, option) : `${option.letter}. ${option.text}`
}

const TEXT_TYPES = ['FILL_BLANK', 'OPEN', 'ORDERING', 'MATCHING']

/** Types answered with texts instead of picked options. */
export const isTextType = (type) => TEXT_TYPES.includes(type)

/** The answer before the student touches the question: ordering starts from the shown order. */
export function initialTexts(q) {
  if (q.type === 'ORDERING') return q.options.map((o) => o.text)
  if (q.type === 'MATCHING') return q.options.map(() => '')
  return ['']
}

export const textsReady = (texts) => texts.length > 0 && texts.every((text) => text.trim() !== '')

export function moveItem(texts, i, step) {
  const next = [...texts]
  ;[next[i], next[i + step]] = [next[i + step], next[i]]
  return next
}

/** Pairs the i-th left item; a counterpart that has no free copy left is taken away from the other item. */
export function pickMatch(matches, texts, i, value) {
  const next = texts.map((text, k) => (k === i ? value : text))
  const count = (list) => list.filter((text) => text === value).length
  if (value && count(next) > count(matches)) next[next.findIndex((text, k) => k !== i && text === value)] = ''
  return next
}

/** A text answer on one line: the order with arrows, pairs and accepted spellings separated. */
export function textsLabel(type, texts) {
  return texts.join(type === 'ORDERING' ? ' → ' : type === 'MATCHING' ? '; ' : ' / ')
}
