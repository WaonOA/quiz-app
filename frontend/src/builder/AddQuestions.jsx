import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api } from '../api/client'
import { useDebounced } from '../hooks/useDebounced'
import { useI18n } from '../i18n/I18nProvider'
import { downloadCsv } from '../utils/csv'
import { decodeTable, parseTable, rowsToQuestions } from './importTable'
import { MAX_OPTIONS } from './quizFormState'
import { QUESTION_TYPES } from './questionTypes'

/** Ready questions for the quiz: from the bank or from a table. They are saved with the quiz. */
export function AddQuestions({ onAdd }) {
  const { t } = useI18n()
  const [open, setOpen] = useState(false)
  return (
    <div className="add-questions">
      <details className="card" onToggle={(e) => setOpen(e.currentTarget.open)}>
        <summary>{t('quiz.bank.title')}</summary>
        {open && <QuestionBank onAdd={onAdd} />}
      </details>
      <details className="card">
        <summary>{t('quiz.import.title')}</summary>
        <TableImport onAdd={onAdd} />
      </details>
    </div>
  )
}

// These sit inside the quiz form, so Enter must not submit it.
const keepForm = (e) => {
  if (e.key === 'Enter') e.preventDefault()
}

function QuestionBank({ onAdd }) {
  const { t } = useI18n()
  const [search, setSearch] = useState('')
  const [own, setOwn] = useState(false)
  const query = useDebounced(search.trim(), 300)
  const { data } = useQuery({
    queryKey: ['questions', query, own],
    queryFn: () => api(`/questions?${new URLSearchParams({ q: query, own: String(own) })}`),
    placeholderData: keepPreviousData,
  })
  return (
    <>
      <div className="bank-filters">
        <input
          className="input"
          type="search"
          aria-label={t('quiz.bank.search')}
          placeholder={t('quiz.bank.search')}
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          onKeyDown={keepForm}
        />
        <label>
          <input type="checkbox" checked={own} onChange={(e) => setOwn(e.target.checked)} /> {t('quiz.bank.own')}
        </label>
      </div>
      {data?.length === 0 && <p className="muted">{t('quiz.bank.empty')}</p>}
      <ul className="bank-list">
        {data?.map((item) => (
          <li key={item.id}>
            <div>
              <div>{item.question.text}</div>
              <div className="muted small">
                {t(`enum.questionType.${item.question.type}`)} · {item.quizTitle}
                {!item.own && ` · ${item.authorName}`}
              </div>
            </div>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => onAdd([item.question])}>
              {t('quiz.bank.add')}
            </button>
          </li>
        ))}
      </ul>
    </>
  )
}

function TableImport({ onAdd }) {
  const { t } = useI18n()
  const [text, setText] = useState('')
  const [errors, setErrors] = useState([])
  const [added, setAdded] = useState(0)

  const typeNames = Object.fromEntries(
    QUESTION_TYPES.flatMap((type) => [
      [type.toLowerCase(), type],
      [t(`enum.questionType.${type}`).toLowerCase(), type],
    ]),
  )

  /** All or nothing: a table with mistakes is corrected and sent again without duplicates. */
  function load(source) {
    const result = rowsToQuestions(parseTable(source), typeNames)
    setErrors(result.errors)
    setAdded(result.errors.length ? 0 : result.questions.length)
    if (result.errors.length) return
    onAdd(result.questions)
    setText('')
  }

  function template() {
    const name = (type) => t(`enum.questionType.${type}`)
    const pad = (answers) => [...answers, ...Array(MAX_OPTIONS - answers.length).fill('')]
    downloadCsv('quiz-template.csv', [
      [
        t('stats.col.question'),
        t('stats.col.type'),
        ...Array.from({ length: MAX_OPTIONS }, (_, i) => t('quiz.import.col.answer', i + 1)),
        t('quiz.import.col.correct'),
        t('quiz.import.col.seconds'),
        t('quiz.builder.explanation'),
      ],
      ['2 + 2 × 2 = ?', name('SINGLE_CHOICE'), ...pad(['8', '6', '4']), '2', 30, ''],
      ['2, 4, 5, 9: prime?', name('MULTIPLE_CHOICE'), ...pad(['2', '4', '5', '9']), '1, 3', 40, ''],
      ['5² = ?', name('FILL_BLANK'), ...pad(['25']), '', 30, ''],
      ['1 → 3', name('ORDERING'), ...pad(['1', '2', '3']), '', 30, ''],
      ['Kazakhstan, France', name('MATCHING'), ...pad(['Kazakhstan = Astana', 'France = Paris']), '', 40, ''],
    ])
  }

  return (
    <>
      <p className="muted small">{t('quiz.import.hint')}</p>
      <div className="row">
        <button type="button" className="btn btn-secondary btn-sm" onClick={template}>
          {t('quiz.import.template')}
        </button>
        <label className="btn btn-secondary btn-sm">
          <span>{t('quiz.import.file')}</span>
          <input
            type="file"
            className="visually-hidden"
            accept=".csv,.tsv,.txt"
            onChange={async (e) => {
              const file = e.target.files?.[0]
              e.target.value = ''
              if (file) load(decodeTable(await file.arrayBuffer()))
            }}
          />
        </label>
      </div>
      <div className="form-group">
        <label htmlFor="importCells">{t('quiz.import.paste')}</label>
        <textarea
          id="importCells"
          className="textarea"
          rows={4}
          value={text}
          onChange={(e) => setText(e.target.value)}
        />
      </div>
      <button type="button" className="btn btn-secondary btn-sm" disabled={!text.trim()} onClick={() => load(text)}>
        {t('quiz.import.add')}
      </button>
      {errors.length > 0 && (
        <ul className="field-error" role="alert">
          {errors.map((e, i) => (
            <li key={i}>{t(e.code, ...e.args)}</li>
          ))}
        </ul>
      )}
      {added > 0 && (
        <p className="status-correct" role="status">
          {t('quiz.import.added', added)}
        </p>
      )}
    </>
  )
}
