// The translation dictionaries are the only place texts live (the backend sends message keys).
// These checks used to be MessagesConsistencyTest on the backend's .properties files.
import { readdirSync, readFileSync } from 'node:fs'
import { join, resolve } from 'node:path'
import { describe, expect, test } from 'vitest'
import en from './en.json'
import kk from './kk.json'
import ru from './ru.json'

const dictionaries: Record<string, Record<string, string>> = { en, kk, ru }
const keys = new Set(Object.keys(en))

// Vitest runs from frontend/.
const frontendSrc = resolve('src')
const backendJava = resolve('../backend/src/main/java')

/** Strings that look like keys but are not messages: JPA paths, localStorage names. */
const NOT_KEYS = new Set(['quiz.category', 'quiz.refresh', 'quiz.lang'])

function placeholders(text: string): string[] {
  return [...text.matchAll(/\{(\d+)}/g)].map((m) => m[1]).sort()
}

function files(root: string, extension: RegExp): string[] {
  return (readdirSync(root, { recursive: true }) as string[])
    .filter((f) => extension.test(f) && !/\.test\.tsx?$/.test(f))
    .map((f) => join(root, f))
}

function collect(paths: string[], pattern: RegExp, into: Set<string>) {
  for (const path of paths) {
    for (const match of readFileSync(path, 'utf8').matchAll(pattern)) into.add(match[1])
  }
}

describe('translation dictionaries', () => {
  test('every language has exactly the same keys', () => {
    expect(keys.size).toBeGreaterThan(100)
    for (const [lang, dict] of Object.entries(dictionaries)) {
      const own = Object.keys(dict)
      expect(own.filter((k) => !keys.has(k)), `keys only in ${lang}.json`).toEqual([])
      expect([...keys].filter((k) => !(k in dict)), `keys missing in ${lang}.json`).toEqual([])
    }
  })

  test('no empty texts', () => {
    for (const [lang, dict] of Object.entries(dictionaries)) {
      const empty = Object.entries(dict).filter(([, v]) => !v.trim()).map(([k]) => k)
      expect(empty, `empty in ${lang}.json`).toEqual([])
    }
  })

  test('{n} placeholders are the same as in English', () => {
    for (const [lang, dict] of Object.entries(dictionaries)) {
      const wrong = [...keys].filter((k) => placeholders(dict[k] ?? '').join() !== placeholders(en[k as keyof typeof en]).join())
      expect(wrong, `placeholders differ in ${lang}.json`).toEqual([])
    }
  })

  test('plural keys have the forms one, few and many', () => {
    const plurals = new Set([...keys].filter((k) => k.startsWith('plural.')).map((k) => k.slice(0, k.lastIndexOf('.'))))
    expect(plurals.size).toBeGreaterThan(0)
    for (const plural of plurals) {
      for (const form of ['one', 'few', 'many']) expect(keys.has(`${plural}.${form}`), `${plural}.${form}`).toBe(true)
    }
  })

  test('every key the frontend or the backend uses exists', () => {
    const referenced = new Set<string>()
    const ts = files(frontendSrc, /\.tsx?$/)
    collect(ts, /\btp?\(\s*'([a-zA-Z][\w.]+)'/g, referenced)
    collect(ts, /\bkey:\s*'([a-zA-Z][\w.]+)'/g, referenced)
    const java = files(backendJava, /\.java$/)
    collect(java, /"((?:validation|error|live\.error|dashboard|quiz|common|auth)\.[a-zA-Z][\w.]*[a-zA-Z])"/g, referenced)
    collect(java, /\{(validation\.[\w.]+)}/g, referenced)

    const missing = [...referenced].filter(
      (k) =>
        !keys.has(k) &&
        !k.endsWith('.') && // dynamic prefix, e.g. 'enum.questionType.' + type
        !NOT_KEYS.has(k) &&
        !keys.has(`${k}.one`) && // tp('plural.x') → plural.x.one/few/many
        ![...keys].some((existing) => existing.startsWith(`${k}.`)),
    )
    expect(referenced.size).toBeGreaterThan(100)
    expect(missing.sort()).toEqual([])
  })
})
