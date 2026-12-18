/**
 * A quiz laid out for paper: numbered questions with lettered answers and the answer key.
 * Built from the quiz form the author edits, so it shows what the quiz has now, the right answers included.
 */

const letter = (i) => String.fromCharCode(65 + i)

/** The same mix every time for one question, and never the right order when there is more than one item. */
function mixed(items, seed) {
  const out = items.map((item, i) => ({ item, i }))
  let state = (seed * 2654435761) % 4294967296 || 1
  const next = () => {
    state = (state * 1664525 + 1013904223) % 4294967296
    return state / 4294967296
  }
  for (let i = out.length - 1; i > 0; i--) {
    const j = Math.floor(next() * (i + 1))
    ;[out[i], out[j]] = [out[j], out[i]]
  }
  if (out.length > 1 && out.every((o, k) => o.i === k)) out.push(out.shift())
  return out
}

function item(q, number, index) {
  const options = (q.options ?? []).filter((o) => o.text?.trim())
  const base = { number, type: q.type, text: q.text, imageUrl: q.imageUrl ?? null, key: null }
  const seed = q.id ?? index + 1
  switch (q.type) {
    case 'SLIDE':
      return { ...base, explanation: q.explanation ?? '' }
    case 'OPEN':
      return base
    case 'FILL_BLANK':
      return { ...base, key: [options.map((o) => o.text).join(' / ')] }
    case 'ORDERING': {
      const order = mixed(options, seed)
      const choices = order.map((o, k) => ({ label: letter(k), text: o.item.text }))
      return { ...base, choices, key: options.map((_, i) => letter(order.findIndex((o) => o.i === i))) }
    }
    case 'MATCHING': {
      const right = mixed(options, seed)
      return {
        ...base,
        left: options.map((o, i) => ({ label: String(i + 1), text: o.text })),
        right: right.map((o, k) => ({ label: letter(k), text: o.item.matchText ?? '' })),
        key: options.map((_, i) => `${i + 1} – ${letter(right.findIndex((o) => o.i === i))}`),
      }
    }
    default: {
      const choices = options.map((o, i) => ({ label: letter(i), text: o.text }))
      const key = q.type === 'POLL' ? null : options.flatMap((o, i) => (o.correct ? [letter(i)] : []))
      return { ...base, choices, key }
    }
  }
}

export function buildSheet(form) {
  let number = 0
  const items = form.questions.map((q, i) => item(q, q.type === 'SLIDE' ? null : ++number, i))
  return { title: form.title, description: form.description ?? '', items }
}

const BLANK = '______________________________'

function keyText(it, t) {
  if (it.key) return it.key.join(', ')
  return t(it.type === 'POLL' ? 'print.poll' : 'print.open')
}

/**
 * The sheet as lines for the page and for Word. `style`: title, subtitle, question, option, plain;
 * `pageBreak` starts a new page; `image` is shown on the page only.
 */
export function sheetLines(sheet, t, withKey) {
  const lines = [{ text: sheet.title, style: 'title' }]
  if (sheet.description) lines.push({ text: sheet.description, style: 'subtitle' })
  lines.push({
    text: `${t('print.name')}: ${BLANK}   ${t('print.class')}: __________   ${t('print.date')}: __________`,
    style: 'plain',
  })
  for (const it of sheet.items) {
    if (it.type === 'SLIDE') {
      lines.push({ text: it.text, style: 'question' })
      if (it.imageUrl) lines.push({ image: it.imageUrl })
      if (it.explanation) lines.push({ text: it.explanation, style: 'plain' })
      continue
    }
    const many = it.type === 'MULTIPLE_CHOICE' ? ` ${t('print.chooseMany')}` : ''
    lines.push({ text: `${it.number}. ${it.text}${many}`, style: 'question' })
    if (it.imageUrl) lines.push({ image: it.imageUrl })
    const option = (c, i) => {
      const text = it.type === 'TRUE_FALSE' ? t(i === 0 ? 'common.answer.true' : 'common.answer.false') : c.text
      lines.push({ text: `${c.label}) ${text}`, style: 'option' })
    }
    if (it.type === 'MATCHING') {
      it.left.forEach((c) => lines.push({ text: `${c.label}) ${c.text}`, style: 'option' }))
      it.right.forEach((c) => lines.push({ text: `${c.label}) ${c.text}`, style: 'option' }))
      lines.push({ text: `${t('print.pairs')}: ${BLANK}`, style: 'option' })
    } else if (it.type === 'FILL_BLANK') {
      lines.push({ text: `${t('print.answer')}: ${BLANK}`, style: 'option' })
    } else if (it.type === 'OPEN') {
      for (let i = 0; i < 3; i++) lines.push({ text: BLANK + BLANK, style: 'option' })
    } else {
      it.choices.forEach(option)
      if (it.type === 'ORDERING') lines.push({ text: `${t('print.order')}: ${BLANK}`, style: 'option' })
    }
  }
  if (withKey) {
    lines.push({ text: `${t('print.key')}: ${sheet.title}`, style: 'title', pageBreak: true })
    for (const it of sheet.items) {
      if (it.number !== null) lines.push({ text: `${it.number}. ${keyText(it, t)}`, style: 'plain' })
    }
  }
  return lines
}
