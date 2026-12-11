// Converts the backend's messages_{ru,kk,en}.properties into src/i18n/{ru,kk,en}.json.
// Run after changing translations: npm run i18n
import { readFileSync, writeFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const here = dirname(fileURLToPath(import.meta.url))
const source = resolve(here, '../../backend/src/main/resources/i18n')
const target = resolve(here, '../src/i18n')

function parse(text) {
  const out = {}
  for (const raw of text.split(/\r?\n/)) {
    const line = raw.trim()
    if (!line || line.startsWith('#') || line.startsWith('!')) continue
    const eq = line.indexOf('=')
    if (eq < 0) continue
    out[line.slice(0, eq).trim()] = line.slice(eq + 1).trim()
  }
  return out
}

for (const lang of ['ru', 'kk', 'en']) {
  const messages = parse(readFileSync(resolve(source, `messages_${lang}.properties`), 'utf8'))
  const sorted = Object.fromEntries(Object.entries(messages).sort(([a], [b]) => a.localeCompare(b)))
  writeFileSync(resolve(target, `${lang}.json`), JSON.stringify(sorted, null, 2) + '\n')
  console.log(`${lang}: ${Object.keys(sorted).length} keys`)
}
