/** CSV for Excel: BOM (so Cyrillic and Kazakh letters open correctly), CRLF rows, RFC 4180 quoting. */
export function toCsv(rows) {
  return '﻿' + rows.map((row) => row.map(cell).join(',') + '\r\n').join('')
}

function cell(value) {
  if (typeof value === 'number') return String(value)
  let text = String(value ?? '')
  // A cell starting with = + - @ would run as a formula in a spreadsheet (names are typed by users).
  if (/^[=+\-@]/.test(text)) text = `'${text}`
  return /[",\r\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text
}

/** Saves the rows as a .csv file through a temporary link. */
export function downloadCsv(filename, rows) {
  const url = URL.createObjectURL(new Blob([toCsv(rows)], { type: 'text/csv;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}
