import { MAX_OPTIONS, minOptions, TRUE_FALSE_TEXTS } from './quizFormState'

/** Splits CSV or cells pasted from a spreadsheet into rows; the delimiter is taken from the first line. */
export function parseTable(text) {
  const source = text.replace(/^\uFEFF/, '')
  const head = source.split(/\r?\n/, 1)[0]
  const delimiter = ['\t', ';', ','].reduce((best, d) => (head.split(d).length > head.split(best).length ? d : best))
  const rows = []
  let row = []
  let cell = ''
  let quoted = false
  const endCell = () => {
    row.push(cell.trim())
    cell = ''
  }
  const endRow = () => {
    endCell()
    if (row.some((c) => c !== '')) rows.push(row)
    row = []
  }
  for (let i = 0; i < source.length; i++) {
    const ch = source[i]
    if (quoted) {
      if (ch !== '"') cell += ch
      else if (source[i + 1] === '"') {
        cell += '"'
        i++
      } else quoted = false
    } else if (ch === '"' && cell.trim() === '') {
      quoted = true
      cell = ''
    } else if (ch === delimiter) endCell()
    else if (ch === '\n') endRow()
    else if (ch !== '\r') cell += ch
  }
  endRow()
  return rows
}

/** Columns: question, type, answers 1–6, numbers of the correct ones, seconds, explanation. */
const TYPE = 1
const FIRST_ANSWER = 2
const CORRECT = FIRST_ANSWER + MAX_OPTIONS
const SECONDS = CORRECT + 1
const EXPLANATION = SECONDS + 1

/**
 * Rows (the first one is the header) → questions for the builder and errors with the row number.
 * `types` maps a lower-case type name, in any language the teacher may see, to its code.
 */
export function rowsToQuestions(rows, types) {
  const questions = []
  const errors = []
  rows.slice(1).forEach((row, i) => {
    const line = i + 2
    const fail = (code, ...args) => errors.push({ code: `quiz.import.error.${code}`, args: [line, ...args] })
    const text = row[0] ?? ''
    const answers = row.slice(FIRST_ANSWER, CORRECT).filter(Boolean)
    const correct = (row[CORRECT] ?? '')
      .split(/[^0-9]+/)
      .filter(Boolean)
      .map((n) => Number(n) - 1)
    const typeName = (row[TYPE] ?? '').toLowerCase()
    const type = typeName ? types[typeName] : correct.length > 1 ? 'MULTIPLE_CHOICE' : 'SINGLE_CHOICE'

    if (!text) return fail('text')
    if (!type) return fail('type', row[TYPE])
    const trueFalse = type === 'TRUE_FALSE'
    const texts = trueFalse ? TRUE_FALSE_TEXTS : minOptions(type) === 0 ? [] : answers
    if (texts.length < minOptions(type)) return fail('answers')
    const marked = ['SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'TRUE_FALSE'].includes(type)
    if (marked && (correct.length === 0 || correct.some((n) => n < 0 || n >= texts.length))) return fail('correct')
    if (marked && type !== 'MULTIPLE_CHOICE' && correct.length !== 1) return fail('correct')
    const pairs = texts.map((answer) => {
      const at = answer.indexOf('=')
      return type === 'MATCHING'
        ? [answer.slice(0, at).trim(), answer.slice(at + 1).trim(), at > 0]
        : [answer, '', true]
    })
    if (pairs.some(([left, right, ok]) => !ok || !left || (type === 'MATCHING' && !right))) return fail('pair')

    const seconds = parseInt(row[SECONDS], 10)
    questions.push({
      id: null,
      type,
      text,
      explanation: row[EXPLANATION] ?? '',
      timeLimitSeconds: Number.isNaN(seconds) ? 30 : seconds,
      correctIndex: marked && type !== 'MULTIPLE_CHOICE' ? correct[0] : null,
      options: pairs.map(([left, right], j) => ({
        id: null,
        text: left,
        matchText: right,
        correct: type === 'MULTIPLE_CHOICE' && correct.includes(j),
      })),
      imageUrl: null,
    })
  })
  if (questions.length === 0 && errors.length === 0) errors.push({ code: 'quiz.import.error.empty', args: [] })
  return { questions, errors }
}

/** Excel in Russian saves CSV as windows-1251; everything else is UTF-8. */
export function decodeTable(buffer) {
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(buffer)
  } catch {
    return new TextDecoder('windows-1251').decode(buffer)
  }
}
