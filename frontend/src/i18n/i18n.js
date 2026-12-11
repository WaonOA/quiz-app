import en from './en.json'
import kk from './kk.json'
import ru from './ru.json'

export const LANGS = ['ru', 'kk', 'en']

const DICTS = { ru, kk, en }

/**
 * Bean Validation messages use names; the API sends their values as args in this order:
 * [min, max] for @Size, [value] for @Min / @Max.
 */
const NAMED_ARGS = { min: 0, max: 1, value: 0 }

/** Fills {0}, {1}, … like Java's MessageFormat (and {min} / {max} / {value}); a placeholder without an argument stays. */
export function format(pattern, args) {
  return pattern.replace(/\{(\d+|min|max|value)\}/g, (match, name) => {
    const i = name in NAMED_ARGS ? NAMED_ARGS[name] : Number(name)
    return args[i] !== undefined ? String(args[i]) : match
  })
}

/** Russian has one / few / many; Kazakh and English use one / many (same rules as the backend). */
export function pluralForm(lang, n) {
  const abs = Math.abs(n)
  if (lang === 'ru') {
    const mod10 = abs % 10
    const mod100 = abs % 100
    if (mod10 === 1 && mod100 !== 11) return 'one'
    if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return 'few'
    return 'many'
  }
  return abs === 1 ? 'one' : 'many'
}

export function createT(lang) {
  const messages = DICTS[lang]
  const t = (key, ...args) => {
    const pattern = messages[key]
    if (pattern === undefined) {
      console.warn('Missing translation:', key)
      return key
    }
    return format(pattern, args)
  }
  const tp = (key, n) => t(`${key}.${pluralForm(lang, n)}`, n)
  const has = (key) => messages[key] !== undefined
  return { t, tp, has }
}

export function isLang(value) {
  return typeof value === 'string' && LANGS.includes(value)
}
