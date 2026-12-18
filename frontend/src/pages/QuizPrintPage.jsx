import { useQuery } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { Link, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { PageStatus } from '../components/QueryStatus'
import { usePageTitle } from '../hooks/usePageTitle'
import { useI18n } from '../i18n/I18nProvider'
import { makeDocx } from '../utils/docx'
import { buildSheet, sheetLines } from '../utils/printSheet'
import { ErrorPage } from './ErrorPage'

/** /quizzes/:id/print — the author's quiz as a paper test, with the answer key on its own page. */
export function QuizPrintPage() {
  const { id } = useParams()
  const { t } = useI18n()
  const query = useQuery({ queryKey: ['quizzes', id, 'edit'], queryFn: () => api(`/quizzes/${id}/edit`) })
  const [withKey, setWithKey] = useState(true)
  const form = query.data?.form
  const lines = useMemo(() => (form ? sheetLines(buildSheet(form), t, withKey) : []), [form, t, withKey])
  usePageTitle(form?.title)

  if (query.error instanceof ApiError) return <ErrorPage status={query.error.status} code={query.error.body?.code} />
  if (!form) return <PageStatus query={query} />

  function download() {
    const link = document.createElement('a')
    link.href = URL.createObjectURL(makeDocx(lines))
    link.download = `${form.title.replace(/[\\/:*?"<>|]+/g, ' ').trim() || 'quiz'}.docx`
    link.click()
    setTimeout(() => URL.revokeObjectURL(link.href), 1000)
  }

  return (
    <main className="container container-narrow">
      <div className="no-print">
        <Link className="small" to="/dashboard">
          ← {t('nav.dashboard')}
        </Link>
        <div className="print-toolbar">
          <label className="toggle">
            <input type="checkbox" checked={withKey} onChange={(e) => setWithKey(e.target.checked)} />
            <span className="toggle-track" />
            <span>{t('print.withKey')}</span>
          </label>
          <span className="spacer" />
          <button type="button" className="btn btn-secondary" onClick={download}>
            {t('print.word')}
          </button>
          <button type="button" className="btn btn-primary" onClick={() => window.print()}>
            {t('print.print')}
          </button>
        </div>
        <p className="muted small">{t('print.hint')}</p>
      </div>
      <article className="print-sheet">
        {lines.map((line, i) =>
          line.image ? (
            <img key={i} className="print-image" src={line.image} alt={t('print.picture')} />
          ) : (
            <p key={i} className={`print-${line.style}${line.pageBreak ? ' print-break' : ''}`}>
              {line.text}
            </p>
          ),
        )}
      </article>
    </main>
  )
}
