import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { FieldError, GeneralErrors } from '../components/FieldError'
import { NO_ERRORS, toFormErrors } from '../components/formErrors'
import { WordUpload } from '../components/WordUpload'
import { useI18n } from '../i18n/I18nProvider'
import { MAX_CARDS, MAX_DEFINITION, MAX_TERM, parseCards } from '../utils/importCards'
import { ErrorPage } from './ErrorPage'
import { usePageTitle } from '../hooks/usePageTitle'
import { PageStatus } from '../components/QueryStatus'
import { useShowFirstError } from '../hooks/useShowFirstError'
import { useUnsavedChanges } from '../hooks/useUnsavedChanges'

const row = (card = {}) => ({
  key: crypto.getRandomValues(new Uint32Array(2)).join('-'),
  id: null,
  term: '',
  definition: '',
  ...card,
})
const isBlank = (card) => !card.term.trim() && !card.definition.trim()

/** /sets/new and /sets/:id/edit */
export function CardSetEditPage() {
  const { id } = useParams()
  // gcTime 0: the form starts from what is saved now, not from an old copy.
  const query = useQuery({
    queryKey: ['card-sets', id, 'edit'],
    queryFn: () => api(`/card-sets/${id}`),
    enabled: id !== undefined,
    gcTime: 0,
    staleTime: Infinity,
  })
  const { data, error } = query
  if (error instanceof ApiError) return <ErrorPage status={error.status} code={error.body?.code} />
  if (id === undefined) return <SetForm key="new" />
  if (!data) return <PageStatus query={query} />
  if (!data.mine) return <ErrorPage status={403} code="error.cardSet.notOwner" />
  return <SetForm key={id} id={id} saved={data} />
}

function SetForm({ id, saved }) {
  const { t, tp } = useI18n()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [title, setTitle] = useState(saved?.title ?? '')
  const [description, setDescription] = useState(saved?.description ?? '')
  const [shared, setShared] = useState(saved?.shared ?? false)
  const [cards, setCards] = useState(() => saved?.cards.map((c) => row(c)) ?? [row(), row(), row()])
  const save = useMutation({
    mutationFn: (json) => api(id ? `/card-sets/${id}` : '/card-sets', { method: id ? 'PUT' : 'POST', json }),
    onSuccess: async (created) => {
      markSaved()
      await queryClient.invalidateQueries({ queryKey: ['card-sets'] })
      navigate(`/sets/${id ?? created.id}`)
    },
  })
  const [fromWord, setFromWord] = useState(null)
  const content = JSON.stringify([title, description, shared, cards.filter((c) => !isBlank(c))])
  const [start] = useState(content)
  const markSaved = useUnsavedChanges(content !== start)
  usePageTitle(title || t('sets.new'))
  const errors = useMemo(() => (save.error ? toFormErrors(save.error) : NO_ERRORS), [save.error])
  useShowFirstError(errors, '#set-form')

  function change(next) {
    // The errors name cards by number, so they are wrong once the list changes.
    save.reset()
    setCards(next)
  }

  function addFromWord(found) {
    const filled = cards.filter((c) => !isBlank(c))
    const added = found.cards.slice(0, MAX_CARDS - filled.length)
    setFromWord({ title: found.title, count: added.length })
    if (!added.length) return
    if (!title.trim()) setTitle(found.title)
    change([...filled, ...added.map((c) => row(c))])
  }

  function submit(e) {
    e.preventDefault()
    if (save.isPending) return
    const filled = cards.filter((c) => !isBlank(c))
    // Empty rows go away, so "cards[2]" in an error is the third row on the screen.
    setCards(filled.length ? filled : [row()])
    save.mutate({
      title,
      description,
      shared,
      cards: filled.map((c) => ({ id: c.id, term: c.term, definition: c.definition })),
    })
  }

  return (
    <main className="container container-narrow">
      <div className="page-header">
        <div>
          <Link className="small" to={id ? `/sets/${id}` : '/sets'}>
            ← {id ? saved.title : t('sets.title')}
          </Link>
          <h1>{t(id ? 'sets.edit' : 'sets.new')}</h1>
        </div>
      </div>
      <form id="set-form" onSubmit={submit} noValidate>
        {save.isError && <GeneralErrors errors={errors} />}
        <div className="form-group">
          <label htmlFor="setTitle">{t('sets.name')}</label>
          <input
            id="setTitle"
            className={`input${errors.fields.title ? ' is-invalid' : ''}`}
            maxLength={150}
            value={title}
            onChange={(e) => setTitle(e.target.value)}
          />
          <FieldError error={errors.fields.title} />
        </div>
        <div className="form-group">
          <label htmlFor="setDescription">{t('sets.description')}</label>
          <input
            id="setDescription"
            className="input"
            maxLength={500}
            value={description}
            onChange={(e) => setDescription(e.target.value)}
          />
          <FieldError error={errors.fields.description} />
        </div>
        <div className="form-group">
          <label className="toggle">
            <input type="checkbox" checked={shared} onChange={(e) => setShared(e.target.checked)} />
            <span className="toggle-track" />
            <span>{t('sets.shared')}</span>
          </label>
          <p className="muted small toggle-hint">{t('sets.shared.hint')}</p>
        </div>

        <details className="panel import-cards">
          <summary>{t('word.title')}</summary>
          <WordUpload hint={t('word.hint.cards')} onFound={addFromWord} />
          {fromWord && (
            <p role="status" className={fromWord.count ? 'status-correct' : undefined}>
              {t(fromWord.count ? 'word.added.cards' : 'word.nothing', fromWord.title, fromWord.count)}
            </p>
          )}
        </details>
        <ImportCards
          room={MAX_CARDS - cards.filter((c) => !isBlank(c)).length}
          onAdd={(added) => change([...cards.filter((c) => !isBlank(c)), ...added.map(row)])}
        />

        <h2>{t('sets.cards')}</h2>
        <FieldError error={errors.fields.cards} />
        <ol className="card-rows">
          {cards.map((c, i) => {
            const set = (patch) => change(cards.map((x) => (x.key === c.key ? { ...x, ...patch } : x)))
            const term = errors.fields[`cards[${i}].term`]
            const definition = errors.fields[`cards[${i}].definition`]
            return (
              <li key={c.key}>
                <div>
                  <input
                    className={`input${term ? ' is-invalid' : ''}`}
                    aria-label={t('sets.term.label', i + 1)}
                    placeholder={t('sets.term')}
                    maxLength={MAX_TERM}
                    value={c.term}
                    onChange={(e) => set({ term: e.target.value })}
                  />
                  <FieldError error={term} />
                </div>
                <div>
                  <input
                    className={`input${definition ? ' is-invalid' : ''}`}
                    aria-label={t('sets.definition.label', i + 1)}
                    placeholder={t('sets.definition')}
                    maxLength={MAX_DEFINITION}
                    value={c.definition}
                    onChange={(e) => set({ definition: e.target.value })}
                  />
                  <FieldError error={definition} />
                </div>
                <button
                  type="button"
                  className="icon-btn"
                  aria-label={t('sets.removeCard', i + 1)}
                  onClick={() => change(cards.filter((x) => x.key !== c.key))}
                >
                  ✕
                </button>
              </li>
            )
          })}
        </ol>
        <div className="take-actions">
          <button
            type="button"
            className="btn btn-secondary"
            disabled={cards.length >= MAX_CARDS}
            onClick={() => change([...cards, row()])}
          >
            {t('sets.addCard')}
          </button>
          <button type="submit" className="btn btn-primary btn-wide" disabled={save.isPending}>
            {t('sets.save')} · {tp('plural.cards', cards.filter((c) => !isBlank(c)).length)}
          </button>
        </div>
      </form>
    </main>
  )
}

/** Cards from a pasted list. They are added to the form; nothing is saved yet. */
function ImportCards({ room, onAdd }) {
  const { t, tp } = useI18n()
  const [text, setText] = useState('')
  const { cards, skipped } = parseCards(text)
  const tooMany = cards.length > room
  return (
    <details className="panel import-cards">
      <summary>{t('sets.import.title')}</summary>
      <label htmlFor="importText" className="muted small">
        {t('sets.import.hint')}
      </label>
      <textarea
        id="importText"
        className="textarea"
        rows={7}
        placeholder={t('sets.import.example')}
        value={text}
        onChange={(e) => setText(e.target.value)}
      />
      {skipped.length > 0 && (
        <p className="field-error">
          {t('sets.import.skipped', skipped.slice(0, 10).join(', ') + (skipped.length > 10 ? '…' : ''))}
        </p>
      )}
      {tooMany && <p className="field-error">{t('validation.cardSet.cards')}</p>}
      <button
        type="button"
        className="btn btn-secondary"
        disabled={cards.length === 0 || tooMany}
        onClick={() => {
          onAdd(cards)
          setText('')
        }}
      >
        {t('sets.import.add')}
        {cards.length > 0 && ` · ${tp('plural.cards', cards.length)}`}
      </button>
    </details>
  )
}
