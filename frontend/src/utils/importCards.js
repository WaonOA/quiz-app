export const MAX_CARDS = 500
export const MAX_TERM = 200
export const MAX_DEFINITION = 500

/** What may stand between a term and its definition, the clearest first. */
const SEPARATORS = [/\t+/, /\s+[—–-]\s+/, /\s*;\s*/, /\s*=\s*/, /\s*:\s+/, /\s*,\s*/]

/** One card per line: "term — definition". `skipped` has the numbers of the lines that are not cards. */
export function parseCards(text) {
  const cards = []
  const skipped = []
  text.split(/\r?\n/).forEach((source, i) => {
    const line = source.trim()
    if (!line) return
    const card = split(line)
    if (card) cards.push(card)
    else skipped.push(i + 1)
  })
  return { cards, skipped }
}

function split(line) {
  for (const separator of SEPARATORS) {
    const match = separator.exec(line)
    if (!match) continue
    const term = line.slice(0, match.index).trim()
    const definition = line.slice(match.index + match[0].length).trim()
    if (term && definition && term.length <= MAX_TERM && definition.length <= MAX_DEFINITION)
      return { term, definition }
  }
  return null
}
