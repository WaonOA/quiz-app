import en from './en.json'
import kk from './kk.json'
import ru from './ru.json'

export type Lang = 'ru' | 'kk' | 'en'
export const LANGS: Lang[] = ['ru', 'kk', 'en']

const DICTS: Record<Lang, Record<string, string>> = { ru, kk, en }

/**
 * Bean Validation messages use names; the API sends their values as args in this order:
 * [min, max] for @Size, [value] for @Min / @Max.
 */
const NAMED_ARGS: Record<string, number> = { min: 0, max: 1, value: 0 }

/** Fills {0}, {1}, … like Java's MessageFormat (and {min} / {max} / {value}); a placeholder without an argument stays. */
export function format(pattern: string, args: unknown[]): string {
  return pattern.replace(/\{(\d+|min|max|value)\}/g, (match, name: string) => {
    const i = name in NAMED_ARGS ? NAMED_ARGS[name] : Number(name)
    return args[i] !== undefined ? String(args[i]) : match
  })
}

/** Russian has one / few / many; Kazakh and English use one / many (same rules as the backend). */
export function pluralForm(lang: Lang, n: number): 'one' | 'few' | 'many' {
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

export type T = (key: string, ...args: unknown[]) => string
export type TP = (key: string, n: number) => string

export function createT(lang: Lang): { t: T; tp: TP; has: (key: string) => boolean } {
  const messages = DICTS[lang]
  const t: T = (key, ...args) => {
    const pattern = messages[key]
    if (pattern === undefined) {
      console.warn('Missing translation:', key)
      return key
    }
    return format(pattern, args)
  }
  const tp: TP = (key, n) => t(`${key}.${pluralForm(lang, n)}`, n)
  const has = (key: string) => messages[key] !== undefined
  return { t, tp, has }
}

export function isLang(value: unknown): value is Lang {
  return typeof value === 'string' && (LANGS as string[]).includes(value)
}
