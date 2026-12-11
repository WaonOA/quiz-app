import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { Navigate, useNavigate, useParams, useSearchParams } from 'react-router'
import { api, ApiError } from '../api/client'
import { useCountdown } from '../hooks/useCountdown'
import { useI18n } from '../i18n/I18nProvider'
import { answerText } from '../utils/answers'
import { clock } from '../utils/duration'

export function QuizTakePage() {
    const { id } = useParams()
    const [params] = useSearchParams()
    const code = params.get('code')
    const { t } = useI18n()
    const take = useQuery({
        queryKey: ['take', id, code],
        queryFn: () => api(`/quizzes/${id}/take${code ? `?code=${encodeURIComponent(code)}` : ''}`),
        gcTime: 0,
        refetchOnWindowFocus: false,
    })

    if (take.error) {
        const body = take.error instanceof ApiError ? take.error.body : null
        return (
            <main className="container error-page">
                <div className="error-illustration" aria-hidden="true">
                    ⚠️
                </div>
                <h1>{t('error.generic.title')}</h1>
                <p className="muted">{body ? t(body.code, ...body.args) : t('error.generic.text')}</p>
            </main>
        )
    }
    if (!take.data) return null
    if (take.data.finishedAttemptId) return <Navigate to={`/attempts/${take.data.finishedAttemptId}`} replace />
    if (!take.data.question) return null
    return <QuestionScreen key={take.data.question.questionId} q={take.data.question} />
}

function QuestionScreen({ q }) {
    const { t, tp } = useI18n()
    const navigate = useNavigate()
    const queryClient = useQueryClient()
    const [selected, setSelected] = useState([])
    const [sending, setSending] = useState(false)
    const [timedOut, setTimedOut] = useState(false)
    const [error, setError] = useState(null)
    const sent = useRef(false)
    const multiple = q.type === 'MULTIPLE_CHOICE'
    const trueFalse = q.type === 'TRUE_FALSE'
    const last = q.number === q.total

    async function send(optionIds) {
        if (sent.current) return
        sent.current = true
        setSending(true)
        try {
            const result = await api(`/quizzes/${q.quizId}/take`, {
                method: 'POST',
                json: { attemptId: q.attemptId, questionId: q.questionId, optionIds },
            })
            if (result.finished) navigate(`/attempts/${result.attemptId}`, { replace: true })
            else await queryClient.invalidateQueries({ queryKey: ['take'] })
        } catch (e) {
            sent.current = false
            setSending(false)
            setError(e instanceof ApiError ? t(e.body.code, ...e.body.args) : t('error.generic.text'))
        }
    }

    const left = useCountdown(
        q.remainingSeconds,
        () => {
            // Time is over: the answer counts as empty, whatever is selected.
            setTimedOut(true)
            setSelected([])
            void send([])
        },
        q.questionId,
    )

    function toggle(optionId) {
        if (sent.current) return
        setSelected((s) =>
            multiple ? (s.includes(optionId) ? s.filter((x) => x !== optionId) : [...s, optionId]) : [optionId],
        )
    }

    // Keyboard shortcuts: 1–6 or A–F pick (or toggle) an option.
    const toggleRef = useRef(toggle)
    toggleRef.current = toggle
    useEffect(() => {
        function onKey(e) {
            if (e.ctrlKey || e.metaKey || e.altKey) return
            const target = e.target
            if (target instanceof HTMLInputElement && target.type !== 'radio' && target.type !== 'checkbox') return
            if (target instanceof HTMLTextAreaElement) return
            const key = e.key.toLowerCase()
            let index = '123456'.indexOf(key)
            if (index < 0) index = 'abcdef'.indexOf(key)
            const option = q.options[index]
            if (index >= 0 && option) toggleRef.current(option.id)
        }
        document.addEventListener('keydown', onKey)
        return () => document.removeEventListener('keydown', onKey)
    }, [q.options])

    async function exit() {
        if (!window.confirm(t('quiz.take.js.exitConfirm'))) return
        sent.current = true
        try {
            await api(`/attempts/${q.attemptId}/exit`, { method: 'POST' })
        } finally {
            navigate('/dashboard')
        }
    }

    const progress = Math.round(((q.number - 1) * 100) / q.total)
    const hint = timedOut
        ? t('quiz.take.js.timeUp')
        : selected.length === 0
          ? ''
          : multiple
            ? `✓ ${t('quiz.take.js.selectedMany', tp('plural.answers', selected.length))}`
            : `✓ ${t('quiz.take.js.selected')}`

    return (
        <main className="container take-page">
            <div className="take-top">
                <div>
                    <h1>{q.quizTitle}</h1>
                    <p className="muted">{tp('plural.questions', q.total)}</p>
                </div>
                <button type="button" className="btn btn-secondary" onClick={() => void exit()}>
                    {t('quiz.take.exit')}
                </button>
            </div>

            <div className="take-body">
                <div className="take-progress-row">
                    <span>{t('quiz.take.questionOf', q.number, q.total)}</span>
                    <span
                        className={`timer${left <= 5 ? ' warning' : ''}`}
                        role="timer"
                        aria-label={t('quiz.take.timeLeft')}
                    >
                        <span>{clock(left)}</span> <span className="muted">{t('quiz.take.remaining')}</span>
                    </span>
                </div>
                <div
                    className="progress"
                    role="progressbar"
                    aria-valuenow={progress}
                    aria-valuemin={0}
                    aria-valuemax={100}
                    aria-label={t('quiz.take.progress')}
                >
                    <div className="progress-bar" style={{ width: `${progress}%` }} />
                </div>

                <form
                    onSubmit={(e) => {
                        e.preventDefault()
                        // After the time is up, Next retries the empty answer if sending it failed.
                        if (timedOut) void send([])
                        else if (selected.length > 0) void send(selected)
                    }}
                >
                    {error && (
                        <div className="alert alert-error" role="alert">
                            {error}
                        </div>
                    )}
                    <section className="take-question">
                        {q.imageUrl && (
                            <img className="question-image" src={q.imageUrl} alt={t('quiz.take.imageAlt')} />
                        )}
                        <div className="question-text" id="question-text">
                            {q.text}
                        </div>
                        <p className="muted select-hint">
                            {t(multiple ? 'quiz.take.selectAll' : 'quiz.take.selectOne')}
                        </p>
                        <div
                            className={`options${trueFalse ? ' options-tf' : ''}`}
                            role={multiple ? 'group' : 'radiogroup'}
                            aria-labelledby="question-text"
                        >
                            {q.options.map((o) => {
                                const checked = selected.includes(o.id)
                                return (
                                    <label
                                        key={o.id}
                                        className={`radio-option${multiple ? ' checkbox-option' : ''}${checked ? ' selected' : ''}`}
                                    >
                                        <input
                                            type={multiple ? 'checkbox' : 'radio'}
                                            name="optionId"
                                            value={o.id}
                                            checked={checked}
                                            disabled={sending}
                                            onChange={() => toggle(o.id)}
                                        />
                                        {!trueFalse && <span className="letter">{o.letter}</span>}
                                        <span className="option-text">{answerText(t, q.type, o)}</span>
                                    </label>
                                )
                            })}
                        </div>
                    </section>

                    <div className="take-actions">
                        <div>
                            <div
                                className="answer-hint"
                                aria-live="polite"
                                style={timedOut ? { color: 'var(--error)' } : undefined}
                            >
                                {hint}
                            </div>
                            <span className="muted small keyboard-hint">{t('quiz.take.keyboardHint')}</span>
                        </div>
                        <button
                            type="submit"
                            className={`btn btn-primary btn-wide${sending ? ' is-loading' : ''}`}
                            disabled={sending || (!timedOut && selected.length === 0)}
                        >
                            {t(last ? 'quiz.take.finish' : 'quiz.take.next')}
                        </button>
                    </div>
                </form>
            </div>
        </main>
    )
}
