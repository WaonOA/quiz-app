import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { api } from '../api/client'
import { useI18n } from '../i18n/I18nProvider'
import { GeneralErrors } from './FieldError'
import { toFormErrors } from './formErrors'

const MAX_MB = 5

/** Reads a Word file. onFound gets {title, questions, cards}; nothing is saved on the server. */
export function WordUpload({ hint, onFound }) {
  const { t } = useI18n()
  const [tooLarge, setTooLarge] = useState(false)
  const read = useMutation({
    mutationFn: async (file) => {
      const body = new FormData()
      body.append('file', file)
      const found = await api('/import/word', { method: 'POST', body })
      return { ...found, title: file.name.replace(/\.docx$/i, '').slice(0, 150) }
    },
    onSuccess: onFound,
  })

  function choose(file) {
    if (!file || read.isPending) return
    const large = file.size > MAX_MB * 1024 * 1024
    setTooLarge(large)
    read.reset()
    if (!large) read.mutate(file)
  }

  return (
    <>
      <p className="muted small">{hint}</p>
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
      <details className="word-help">
        <summary>{t('word.help')}</summary>
        <p className="muted small">{t('word.help.text')}</p>
        <pre>{t('word.help.example')}</pre>
      </details>
    </>
  )
}
