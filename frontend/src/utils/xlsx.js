/**
 * An Excel workbook (.xlsx) made in the browser: one sheet per table, a bold header row that stays in place while
 * scrolling and has filters, and real numbers, percentages, durations and dates (not text), so Excel can sort and
 * count them. Text is always stored as text, never as a formula.
 */
import { escapeXml, zip } from './zip'

const MAIN = 'http://schemas.openxmlformats.org/spreadsheetml/2006/main'
const REL = 'http://schemas.openxmlformats.org/officeDocument/2006/relationships'
const PKG = 'http://schemas.openxmlformats.org/package/2006/relationships'
const TYPE = 'application/vnd.openxmlformats-officedocument.spreadsheetml'
const XML = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'

/** Cell styles by name: their index in styles.xml. */
const STYLE = { header: 1, percent: 2, seconds: 3, date: 4, title: 5, wrap: 6, label: 7 }

const STYLES =
  XML +
  `<styleSheet xmlns="${MAIN}">` +
  '<numFmts count="3"><numFmt numFmtId="164" formatCode="0&quot;%&quot;"/>' +
  '<numFmt numFmtId="165" formatCode="[m]:ss"/><numFmt numFmtId="166" formatCode="dd.mm.yyyy hh:mm"/></numFmts>' +
  '<fonts count="3"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font>' +
  '<font><b/><sz val="14"/><name val="Calibri"/></font></fonts>' +
  '<fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>' +
  '<fill><patternFill patternType="solid"><fgColor rgb="FFDDEBF7"/><bgColor indexed="64"/></patternFill></fill></fills>' +
  '<borders count="2"><border><left/><right/><top/><bottom/><diagonal/></border>' +
  '<border><left/><right/><top/><bottom style="thin"><color rgb="FF8EA9DB"/></bottom><diagonal/></border></borders>' +
  '<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>' +
  '<cellXfs count="8">' +
  '<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>' +
  '<xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>' +
  '<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>' +
  '<xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>' +
  '<xf numFmtId="166" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="left"/></xf>' +
  '<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>' +
  '<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf>' +
  '<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>' +
  '</cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>'

/** A date-time as the server sends it ("2026-12-01T10:15:00", local time) in Excel's days since 30.12.1899. */
export function excelDate(iso) {
  const [date, time = '00:00:00'] = iso.split('T')
  const [y, m, d] = date.split('-').map(Number)
  const [hh, mm, ss] = time.split(':').map((x) => Number.parseFloat(x) || 0)
  return (Date.UTC(y, m - 1, d, hh, mm, ss) - Date.UTC(1899, 11, 30)) / 86_400_000
}

function column(index) {
  let name = ''
  for (let n = index + 1; n > 0; n = Math.floor((n - 1) / 26)) name = String.fromCharCode(65 + ((n - 1) % 26)) + name
  return name
}

function cellXml(cell, ref, header) {
  const { v, s } = cell !== null && typeof cell === 'object' ? cell : { v: cell, s: header ? 'header' : undefined }
  if (v === null || v === undefined || v === '') return ''
  const style = s ? ` s="${STYLE[s]}"` : ''
  if (s === 'date') return `<c r="${ref}"${style}><v>${excelDate(v)}</v></c>`
  if (s === 'seconds') return `<c r="${ref}"${style}><v>${v / 86400}</v></c>`
  if (typeof v === 'number') return `<c r="${ref}"${style}><v>${v}</v></c>`
  return `<c r="${ref}" t="inlineStr"${style}><is><t xml:space="preserve">${escapeXml(v)}</t></is></c>`
}

function sheetXml({ columns = [], rows, header = false }) {
  const width = Math.max(columns.length, ...rows.map((r) => r.length), 1)
  const cols = columns.map((w, i) => `<col min="${i + 1}" max="${i + 1}" width="${w}" customWidth="1"/>`).join('')
  const data = rows
    .map((row, r) => {
      const cells = row.map((cell, c) => cellXml(cell, `${column(c)}${r + 1}`, header && r === 0)).join('')
      return `<row r="${r + 1}">${cells}</row>`
    })
    .join('')
  const frozen = header
    ? '<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>'
    : '<sheetViews><sheetView workbookViewId="0"/></sheetViews>'
  const filter = header && rows.length > 1 ? `<autoFilter ref="A1:${column(width - 1)}${rows.length}"/>` : ''
  return (
    XML +
    `<worksheet xmlns="${MAIN}" xmlns:r="${REL}">${frozen}<sheetFormatPr defaultRowHeight="15"/>` +
    (cols ? `<cols>${cols}</cols>` : '') +
    `<sheetData>${data}</sheetData>${filter}</worksheet>`
  )
}

/** Excel refuses names with : \ / ? * [ ] or longer than 31 characters. */
const sheetName = (name, i) =>
  name
    .replace(/[:\\/?*[\]]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 31) || `Sheet${i + 1}`

/**
 * `sheets`: [{ name, columns: [widths], header: first row is the header, rows: [[cell]] }]. A cell is a string, a
 * number, or { v, s } with s one of: header, label, title, wrap, percent (a number shown as 72%), seconds (a number
 * of seconds shown as m:ss), date (a server date-time).
 */
export function makeXlsx(sheets) {
  const names = sheets.map((s, i) => sheetName(s.name, i))
  const workbook =
    XML +
    `<workbook xmlns="${MAIN}" xmlns:r="${REL}"><sheets>` +
    names.map((n, i) => `<sheet name="${escapeXml(n)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>`).join('') +
    '</sheets></workbook>'
  const workbookRels =
    XML +
    `<Relationships xmlns="${PKG}">` +
    names
      .map((_, i) => `<Relationship Id="rId${i + 1}" Type="${REL}/worksheet" Target="worksheets/sheet${i + 1}.xml"/>`)
      .join('') +
    `<Relationship Id="rId${names.length + 1}" Type="${REL}/styles" Target="styles.xml"/></Relationships>`
  const types =
    XML +
    '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">' +
    '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>' +
    '<Default Extension="xml" ContentType="application/xml"/>' +
    `<Override PartName="/xl/workbook.xml" ContentType="${TYPE}.sheet.main+xml"/>` +
    `<Override PartName="/xl/styles.xml" ContentType="${TYPE}.styles+xml"/>` +
    names
      .map((_, i) => `<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="${TYPE}.worksheet+xml"/>`)
      .join('') +
    '</Types>'
  const rels =
    XML +
    `<Relationships xmlns="${PKG}"><Relationship Id="rId1" Type="${REL}/officeDocument" Target="xl/workbook.xml"/></Relationships>`
  return new Blob(
    zip([
      ['[Content_Types].xml', types],
      ['_rels/.rels', rels],
      ['xl/workbook.xml', workbook],
      ['xl/_rels/workbook.xml.rels', workbookRels],
      ['xl/styles.xml', STYLES],
      ...sheets.map((s, i) => [`xl/worksheets/sheet${i + 1}.xml`, sheetXml(s)]),
    ]),
    { type: `${TYPE}.sheet` },
  )
}
