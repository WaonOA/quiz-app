/**
 * A Word file (.docx) made in the browser: a zip archive, stored without compression, with the three parts
 * Word needs. Only text lines; pictures stay on the printed page.
 */

const TABLE = Array.from({ length: 256 }, (_, n) => {
  let c = n
  for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1
  return c >>> 0
})

export function crc32(bytes) {
  let crc = 0xffffffff
  for (const b of bytes) crc = TABLE[(crc ^ b) & 0xff] ^ (crc >>> 8)
  return (crc ^ 0xffffffff) >>> 0
}

function zip(files) {
  const encoder = new TextEncoder()
  const parts = []
  const central = []
  let offset = 0
  for (const [name, content] of files) {
    const nameBytes = encoder.encode(name)
    const data = encoder.encode(content)
    const crc = crc32(data)
    const header = (signature, extra) => {
      const head = new DataView(new ArrayBuffer(extra ? 46 : 30))
      let p = 0
      const u32 = (v) => (head.setUint32(p, v, true), (p += 4))
      const u16 = (v) => (head.setUint16(p, v, true), (p += 2))
      u32(signature)
      if (extra) u16(20) // made by
      u16(20) // needed to extract
      u16(0x0800) // names are UTF-8
      u16(0) // stored
      u16(0) // time
      u16(0x21) // date: 1980-01-01
      u32(crc)
      u32(data.length)
      u32(data.length)
      u16(nameBytes.length)
      u16(0)
      if (extra) {
        u16(0) // comment
        u16(0) // disk
        u16(0) // internal attributes
        u32(0) // external attributes
        u32(offset)
      }
      return new Uint8Array(head.buffer)
    }
    const local = header(0x04034b50, false)
    parts.push(local, nameBytes, data)
    central.push(header(0x02014b50, true), nameBytes)
    offset += local.length + nameBytes.length + data.length
  }
  const size = central.reduce((sum, b) => sum + b.length, 0)
  const end = new DataView(new ArrayBuffer(22))
  end.setUint32(0, 0x06054b50, true)
  end.setUint16(8, files.length, true)
  end.setUint16(10, files.length, true)
  end.setUint32(12, size, true)
  end.setUint32(16, offset, true)
  return [...parts, ...central, new Uint8Array(end.buffer)]
}

const escape = (text) => text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')

/** Half-points; bold; centered; left indent in twentieths of a point. */
const STYLES = {
  title: { size: 32, bold: true, center: true, after: 160 },
  subtitle: { size: 22, italic: true, center: true, after: 200 },
  question: { size: 24, bold: true, before: 240, after: 80 },
  option: { size: 24, indent: 425, after: 40 },
  plain: { size: 24, after: 120 },
}

function paragraph(line) {
  const s = STYLES[line.style] ?? STYLES.plain
  const props = [
    line.pageBreak ? '<w:pageBreakBefore/>' : '',
    `<w:spacing w:before="${s.before ?? 0}" w:after="${s.after ?? 0}"/>`,
    s.indent ? `<w:ind w:left="${s.indent}"/>` : '',
    s.center ? '<w:jc w:val="center"/>' : '',
  ].join('')
  const run = [
    '<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/>',
    s.bold ? '<w:b/>' : '',
    s.italic ? '<w:i/>' : '',
    `<w:sz w:val="${s.size}"/>`,
  ].join('')
  return `<w:p><w:pPr>${props}</w:pPr><w:r><w:rPr>${run}</w:rPr><w:t xml:space="preserve">${escape(line.text)}</w:t></w:r></w:p>`
}

export function makeDocx(lines) {
  const body = lines
    .filter((l) => l.text !== undefined)
    .map(paragraph)
    .join('')
  const document =
    '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
    '<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>' +
    body +
    '<w:sectPr><w:pgSz w:w="11906" w:h="16838"/>' +
    '<w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134" w:header="567" w:footer="567" w:gutter="0"/>' +
    '</w:sectPr></w:body></w:document>'
  const types =
    '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
    '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">' +
    '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>' +
    '<Default Extension="xml" ContentType="application/xml"/>' +
    '<Override PartName="/word/document.xml" ' +
    'ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>'
  const rels =
    '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
    '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
    '<Relationship Id="rId1" Target="word/document.xml" ' +
    'Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument"/></Relationships>'
  return new Blob(
    zip([
      ['[Content_Types].xml', types],
      ['_rels/.rels', rels],
      ['word/document.xml', document],
    ]),
    { type: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document' },
  )
}
