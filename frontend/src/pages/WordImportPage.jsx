import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { api } from '../api/client'
import { useAuth } from '../auth/AuthProvider'
import { GeneralErrors } from '../components/FieldError'
import { toFormErrors } from '../components/formErrors'
import { useI18n } from '../i18n/I18nProvider'
import { answerText } from '../utils/answers'
import { needsAnswer, toEditorQuestions } from '../utils/wordImport'

const MAX_MB = 5
/** The last result stays here, so after saving the quiz one can come back for the cards. */
const RESULT = ['word-import']

/** Questions and study cards out of a Word file. Both open in their editors; nothing is saved here. */
export function WordImportPage() {
  const { t } = useI18n()
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const [tooLarge, setTooLarge] = useState(false)
  const { data: result } = useQuery({ queryKey: [...RESULT, user.id], enabled: false, gcTime: Infinity })
  const read = useMutation({
    mutationFn: async (file) => {
      const body = new FormData()
      body.append('file', file)
      const found = await api('/import/word', { method: 'POST', body })
      return { ...found, title: file.name.replace(/\.docx$/i, '').slice(0, 150), loadedAt: Date.now() }
    },
    onSuccess: (found) => queryClient.setQueryData([...RESULT, user.id], found),
  })

  function choose(file) {
    if (!file || read.isPending) return
    const large = file.size > MAX_MB * 1024 * 1024
    setTooLarge(large)
    read.reset()
    if (!large) read.mutate(file)
  }

  return (
    <main className="container container-narrow">
      <div className="page-header">
        <div>
          <Link className="small" to="/dashboard">
            ← {t('common.backToDashboard')}
          </Link>
          <h1>{t('word.title')}</h1>
          <p className="muted">{t('word.subtitle')}</p>
        </div>
      </div>
      {read.isError && <GeneralErrors errors={toFormErrors(read.error)} />}
      {tooLarge && (
        <div className="alert alert-error" role="alert">
          {t('word.tooLarge', MAX_MB)}
        </div>
      )}
      <label
        className="word-drop"
        onDragOver={(e) => e.preventDefault()}
        onDrop={(e) => {
          e.preventDefault()
          choose(e.dataTransfer.files[0])
        }}
      >
        <strong>{t(read.isPending ? 'word.reading' : 'word.choose')}</strong>
        <span className="muted small">{t('word.drop', MAX_MB)}</span>
        <input
          type="file"
          className="visually-hidden"
          accept=".docx,.doc"
          disabled={read.isPending}
          onChange={(e) => {
            const file = e.target.files?.[0]
            e.target.value = ''
            choose(file)
          }}
        />
      </label>
      <details className="panel word-help" open={!result}>
        <summary>{t('word.help')}</summary>
        <p className="muted small">{t('word.help.text')}</p>
        <pre>{t('word.help.example')}</pre>
      </details>
      {result && !read.isPending && <Found key={result.loadedAt} result={result} />}
    </main>
  )
}

function Found({ result }) {
  const { t, tp } = useI18n()
  const { user } = useAuth()
  const navigate = useNavigate()
  const questions = user.role === 'TEACHER' ? result.questions : []
  const { cards, title } = result
  // Questions made from definitions are extra when the file has its own ones.
  const own = questions.some((q) => !q.fromCard)
  const [q, toggleQuestion, allQuestions] = useChosen(questions, (item) => !own || !item.fromCard)
  const [c, toggleCard, allCards] = useChosen(cards, () => true)
  const unmarked = questions.filter((item, i) => q[i] && needsAnswer(item)).length

  if (!questions.length && !cards.length) {
    return (
      <div className="empty-state">
        <h2>{t('word.nothing')}</h2>
        <p>{t('word.nothing.text')}</p>
      </div>
    )
  }
  return (
    <>
      <p role="status">
        {t('word.found', title)} {questions.length > 0 && `${tp('plural.questions', questions.length)}, `}
        {tp('plural.cards', cards.length)}.
      </p>
      {questions.length > 0 && (
        <FoundList
          title={t('word.questions')}
          chosen={q}
          onAll={allQuestions}
          button={t('word.createQuiz')}
          note={unmarked > 0 && t('word.unmarked', unmarked)}
          onCreate={() => {
            const picked = questions.filter((_, i) => q[i])
            const imported = { title, questions: toEditorQuestions(picked, (text) => t('word.whichTerm', text)) }
            navigate('/quizzes/new', { state: { imported } })
          }}
        >
          {questions.map((item, i) => (
            <FoundItem key={i} checked={q[i]} onToggle={() => toggleQuestion(i)}>
              <strong>{item.text}</strong>
              <span className="muted small">
                {t(`enum.questionType.${item.type}`)}
                {item.fromCard && ` · ${t('word.fromCard')}`}
                {needsAnswer(item) && <span className="field-error"> · {t('word.noAnswer')}</span>}
              </span>
              <span className="small found-options">
                {item.options.map((o, j) => {
                  const right = o.correct || item.correctIndex === j || item.type === 'FILL_BLANK'
                  const letter = 'ABCDEF'[j]
                  return (
                    <span key={j} className={right ? 'found-right' : 'muted'}>
                      {right && '✓ '}
                      {answerText(t, item.type, { ...o, letter })}
                    </span>
                  )
                })}
              </span>
            </FoundItem>
          ))}
        </FoundList>
      )}
      {cards.length > 0 && (
        <FoundList
          title={t('sets.title')}
          chosen={c}
          onAll={allCards}
          button={t('word.createSet')}
          onCreate={() =>
            navigate('/sets/new', { state: { imported: { title, cards: cards.filter((_, i) => c[i]) } } })
          }
        >
          {cards.map((card, i) => (
            <FoundItem key={i} checked={c[i]} onToggle={() => toggleCard(i)}>
              <strong>{card.term}</strong>
              <span>{card.definition}</span>
            </FoundItem>
          ))}
        </FoundList>
      )}
    </>
  )
}

function useChosen(items, initial) {
  const [chosen, setChosen] = useState(() => items.map(initial))
  return [
    chosen,
    (i) => setChosen((list) => list.map((on, k) => (k === i ? !on : on))),
    (on) => setChosen((list) => list.map(() => on)),
  ]
}

function FoundList({ title, chosen, onAll, button, note, onCreate, children }) {
  const { t } = useI18n()
  const count = chosen.filter(Boolean).length
  return (
    <section className="section found">
      <div className="section-title">
        <h2>
          {title}{' '}
          <span className="muted">
            {count} / {chosen.length}
          </span>
        </h2>
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          aria-label={`${t(count ? 'word.none' : 'word.all')}: ${title}`}
          onClick={() => onAll(!count)}
        >
          {t(count ? 'word.none' : 'word.all')}
        </button>
      </div>
      <ul className="found-list">{children}</ul>
      {note && <p className="field-error">{note}</p>}
      <button type="button" className="btn btn-primary" disabled={!count} onClick={onCreate}>
        {button} · {count}
      </button>
    </section>
  )
}

function FoundItem({ checked, onToggle, children }) {
  return (
    <li>
      <label>
        <input type="checkbox" checked={checked} onChange={onToggle} />
        <span className="found-item">{children}</span>
      </label>
    </li>
  )
}
