import { makeXlsx } from './xlsx'

const BUCKETS = ['0–20', '21–40', '41–60', '61–80', '81–100']

function now() {
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}:00`
}

/** The statistics of one quiz as an Excel workbook: summary, leaderboard, hardest questions and every attempt. */
export function statisticsWorkbook({ t, stats, title, period, attempts }) {
  const label = (text) => ({ v: text, s: 'label' })
  const header = (text) => ({ v: text, s: 'header' })
  const summary = {
    name: t('stats.xlsx.summary'),
    columns: [30, 40],
    rows: [
      [{ v: t('stats.resultsFor', title), s: 'title' }],
      [],
      [label(t('stats.quiz')), title],
      [label(t('stats.period')), t(`enum.period.${period}`)],
      [label(t('stats.xlsx.exported')), { v: now(), s: 'date' }],
      [],
      [label(t('stats.xlsx.average')), { v: stats.averageScore, s: 'percent' }],
      [label(t('stats.xlsx.started')), stats.attempts],
      [label(t('stats.xlsx.completed')), stats.completedAttempts],
      [label(t('stats.xlsx.rate')), { v: stats.completionRate, s: 'percent' }],
      [],
      [header(t('stats.xlsx.range')), header(t('stats.xlsx.count'))],
      ...BUCKETS.map((range, i) => [range, stats.distribution[i] ?? 0]),
    ],
  }
  const leaderboard = {
    name: t('stats.xlsx.leaderboard'),
    columns: [8, 30, 22, 16, 20],
    header: true,
    rows: [
      [t('stats.xlsx.place'), t('stats.col.student'), t('stats.xlsx.best'), t('stats.xlsx.time'), t('stats.xlsx.left')],
      ...stats.leaderboard.map((r) => [
        r.place,
        r.studentName,
        { v: r.bestScore, s: 'percent' },
        { v: r.timeSpentSeconds, s: 'seconds' },
        r.leftPageCount ?? 0,
      ]),
    ],
  }
  const hardest = {
    name: t('stats.xlsx.hardest'),
    columns: [70, 12, 16],
    header: true,
    rows: [
      [t('stats.col.question'), t('stats.col.answers'), t('stats.xlsx.correct')],
      ...stats.hardestQuestions.map((h) => [
        { v: h.text, s: 'wrap' },
        h.answers,
        { v: h.correctPercent, s: 'percent' },
      ]),
    ],
  }
  const all = {
    name: t('stats.xlsx.attempts'),
    columns: [30, 18, 16, 14, 10, 10, 16, 12, 20],
    header: true,
    rows: [
      [
        t('stats.col.student'),
        t('stats.xlsx.started.at'),
        t('stats.xlsx.status'),
        t('stats.xlsx.score'),
        t('stats.xlsx.right'),
        t('stats.xlsx.wrong'),
        t('stats.xlsx.time'),
        t('stats.xlsx.mode'),
        t('stats.xlsx.left'),
      ],
      ...attempts.map((a) => [
        a.studentName,
        { v: a.startedAt, s: 'date' },
        a.completed ? t('stats.xlsx.finished') : t('report.notFinished'),
        a.completed ? { v: a.scorePercent, s: 'percent' } : null,
        a.completed ? a.correctCount : null,
        a.completed ? a.incorrectCount : null,
        a.completed ? { v: a.timeSpentSeconds, s: 'seconds' } : null,
        a.live ? t('common.live') : t('stats.xlsx.regular'),
        a.leftPageCount ?? 0,
      ]),
    ],
  }
  return makeXlsx([summary, leaderboard, hardest, all])
}

/** Saves the workbook as "Statistics - <quiz>.xlsx". */
export function downloadStatisticsXlsx(input) {
  const blob = statisticsWorkbook(input)
  const name = `${input.t('nav.statistics')} - ${input.title}`.replace(/[\\/:*?"<>|]+/g, ' ').trim()
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `${name}.xlsx`
  document.body.appendChild(link)
  link.click()
  link.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
