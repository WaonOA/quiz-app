import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api } from '../api/client'
import { GeneralErrors } from '../components/FieldError'
import { toFormErrors } from '../components/formErrors'
import { WordUpload } from '../components/WordUpload'
import { useI18n } from '../i18n/I18nProvider'

/**
 * Questions from a Word file go straight into the quiz editor, where mistakes can be corrected.
 * `unmarked` = numbers of the questions that still have no right answer.
 */
export function WordQuestions({ open, unmarked, onAdd }) {
  const { t } = useI18n()
  const [file, setFile] = useState(null)

  const toEditor = (q) => ({
    id: null,
    type: q.type,
    text: q.fromCard ? t('word.whichTerm', q.text) : q.text,
    explanation: q.explanation,
    timeLimitSeconds: q.timeLimitSeconds,
    correctIndex: q.correctIndex,
    options: q.options.map((o) => ({ id: null, text: o.text, matchText: '', correct: o.correct })),
    imageUrl: null,
  })

  function found({ title, questions, cards }) {
    const own = questions.filter((q) => !q.fromCard)
    // Questions made from definitions are extra when the file has its own ones.
    const added = own.length ? own : questions
    setFile({
      key: Date.now(),
      title,
      cards,
      added: added.length,
      extra: own.length ? questions.slice(own.length) : [],
    })
    if (added.length) onAdd(added.map(toEditor), title)
  }

  return (
    <details className="card word-questions" open={open}>
      <summary>{t('word.title')}</summary>
      <WordUpload hint={t('word.hint')} onFound={found} />
      {file && (
        <div className="word-result">
          <p role="status" className={file.added ? 'status-correct' : undefined}>
            {file.added
              ? t('word.added', file.title, file.added)
              : t(file.cards.length ? 'word.onlyCards' : 'word.nothing', file.title)}
          </p>
          {unmarked.length > 0 && <p className="field-error">{t('word.unmarked', unmarked.join(', '))}</p>}
          <div className="row">
            {file.extra.length > 0 && (
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => {
                  onAdd(file.extra.map(toEditor), file.title)
                  setFile({ ...file, added: file.added + file.extra.length, extra: [] })
                }}
              >
                {t('word.addExtra', file.extra.length)}
              </button>
            )}
            {file.cards.length > 0 && <SaveCards key={file.key} file={file} />}
          </div>
        </div>
      )}
    </details>
  )
}

/** The quiz is not saved yet, so the cards are saved without leaving the page. */
function SaveCards({ file }) {
  const { t } = useI18n()
  const queryClient = useQueryClient()
  const save = useMutation({
    mutationFn: () =>
      api('/card-sets', {
        method: 'POST',
        json: {
          title: file.title,
          description: '',
          shared: false,
          cards: file.cards.map((c) => ({ id: null, term: c.term, definition: c.definition })),
        },
      }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['card-sets'] }),
  })
  if (save.isSuccess) {
    return (
      <span role="status">
        {t('word.cardsSaved')}{' '}
        <a href={`/sets/${save.data.id}`} target="_blank" rel="noreferrer">
          {t('word.openSet')}
        </a>
      </span>
    )
  }
  return (
    <>
      <button
        type="button"
        className="btn btn-secondary btn-sm"
        disabled={save.isPending}
        onClick={() => save.mutate()}
      >
        {t('word.saveCards', file.cards.length)}
      </button>
      {save.isError && <GeneralErrors errors={toFormErrors(save.error)} />}
    </>
  )
}
