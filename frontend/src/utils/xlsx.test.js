import { expect, test } from 'vitest'
import { unzipText } from '../test/unzip'
import { excelDate, makeXlsx } from './xlsx'

test('a workbook has one sheet per table, with styled headers, numbers, durations and dates', async () => {
  const blob = makeXlsx([
    {
      name: 'Summary',
      columns: [30, 20],
      rows: [
        [{ v: 'Algebra', s: 'title' }],
        [
          { v: 'Average, %', s: 'label' },
          { v: 72, s: 'percent' },
        ],
      ],
    },
    {
      name: 'Leaderboard: [top]',
      columns: [8, 24, 12, 12],
      header: true,
      rows: [
        ['#', 'Student', 'Best, %', 'Time'],
        [1, 'Dana <&> "D"', { v: 100, s: 'percent' }, { v: 61, s: 'seconds' }],
        [2, '=cmd', { v: 90, s: 'percent' }, { v: '2026-12-01T10:15:00', s: 'date' }],
      ],
    },
  ])
  expect(blob.type).toBe('application/vnd.openxmlformats-officedocument.spreadsheetml.sheet')
  const files = await unzipText(blob)
  expect(Object.keys(files)).toEqual([
    '[Content_Types].xml',
    '_rels/.rels',
    'xl/workbook.xml',
    'xl/_rels/workbook.xml.rels',
    'xl/styles.xml',
    'xl/worksheets/sheet1.xml',
    'xl/worksheets/sheet2.xml',
  ])
  // Sheet names lose the characters Excel forbids.
  expect(files['xl/workbook.xml']).toContain('<sheet name="Summary" sheetId="1" r:id="rId1"/>')
  expect(files['xl/workbook.xml']).toContain('<sheet name="Leaderboard top" sheetId="2" r:id="rId2"/>')

  const board = files['xl/worksheets/sheet2.xml']
  expect(board).toContain('<pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/>')
  expect(board).toContain('<autoFilter ref="A1:D3"/>')
  expect(board).toContain('<col min="2" max="2" width="24" customWidth="1"/>')
  expect(board).toContain('<c r="A1" t="inlineStr" s="1"><is><t xml:space="preserve">#</t></is></c>')
  expect(board).toContain('<c r="A2"><v>1</v></c>')
  expect(board).toContain('<t xml:space="preserve">Dana &lt;&amp;&gt; &quot;D&quot;</t>')
  expect(board).toContain('<c r="C2" s="2"><v>100</v></c>')
  expect(board).toContain(`<c r="D2" s="3"><v>${61 / 86400}</v></c>`)
  expect(board).toContain(`<c r="D3" s="4"><v>${excelDate('2026-12-01T10:15:00')}</v></c>`)
  // Text is never a formula.
  expect(board).toContain('<c r="B3" t="inlineStr"><is><t xml:space="preserve">=cmd</t></is></c>')
  expect(board).not.toContain('<f>')

  const summary = files['xl/worksheets/sheet1.xml']
  expect(summary).not.toContain('<pane')
  expect(summary).toContain('<c r="A1" t="inlineStr" s="5">')
  expect(files['xl/styles.xml']).toContain('formatCode="[m]:ss"')
})

test('dates count days from 30 December 1899, as Excel does', () => {
  expect(excelDate('2026-12-01T00:00:00')).toBe(46357)
  expect(excelDate('2026-12-01T12:00:00')).toBe(46357.5)
})
