/**
 * A Word file (.docx) made in the browser: a zip archive, stored without compression, with the three parts
 * Word needs. Only text lines; pictures stay on the printed page.
 */

import { escapeXml as escape, zip } from './zip'

export { crc32 } from './zip'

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
