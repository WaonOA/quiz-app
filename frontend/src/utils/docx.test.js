import { expect, test } from 'vitest'
import { crc32, makeDocx } from './docx'

/** The files of a zip archive written without compression. */
async function unzip(blob) {
  const bytes = new Uint8Array(await blob.arrayBuffer())
  const view = new DataView(bytes.buffer)
  const files = {}
  let at = 0
  while (view.getUint32(at, true) === 0x04034b50) {
    const size = view.getUint32(at + 18, true)
    const nameLength = view.getUint16(at + 26, true)
    const name = new TextDecoder().decode(bytes.slice(at + 30, at + 30 + nameLength))
    const start = at + 30 + nameLength + view.getUint16(at + 28, true)
    files[name] = {
      text: new TextDecoder().decode(bytes.slice(start, start + size)),
      crc: view.getUint32(at + 14, true),
    }
    at = start + size
  }
  return files
}

test('crc32 is the one zip expects', () => {
  expect(crc32(new TextEncoder().encode('hello'))).toBe(0x3610a686)
})

test('a Word file holds the lines in order, escaped, with a page break before the key', async () => {
  const blob = makeDocx([
    { text: 'Тест <1> & "2"', style: 'title' },
    { text: 'A) Paris', style: 'option' },
    { text: 'Ответы', style: 'question', pageBreak: true },
    { image: '/uploads/x.png' },
  ])
  expect(blob.type).toBe('application/vnd.openxmlformats-officedocument.wordprocessingml.document')
  const files = await unzip(blob)
  expect(Object.keys(files)).toEqual(['[Content_Types].xml', '_rels/.rels', 'word/document.xml'])
  const doc = files['word/document.xml']
  expect(doc.crc).toBe(crc32(new TextEncoder().encode(doc.text)))
  expect(doc.text).toContain('Тест &lt;1&gt; &amp; &quot;2&quot;')
  expect(doc.text.indexOf('A) Paris')).toBeLessThan(doc.text.indexOf('<w:pageBreakBefore/>'))
  expect(doc.text).not.toContain('x.png')
})
