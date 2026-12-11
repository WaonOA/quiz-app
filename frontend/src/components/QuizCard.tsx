import type { ReactNode } from 'react'
import type { QuizCard as QuizCardData } from '../api/types'
import { useI18n } from '../i18n/I18nProvider'
import { categoryLabel } from '../utils/category'
import { durationText } from '../utils/duration'

/** Quiz card of the catalog and of "My quizzes"; head tags and the footer differ per place. */
export function QuizCard({ quiz, tags, meta, footer }: {
  quiz: QuizCardData
  tags?: ReactNode
  meta?: ReactNode
  footer: ReactNode
}) {
  const { t, tp, has } = useI18n()
  return (
    <article className="card quiz-card">
      <div className="quiz-card-head">
        <span className="tag">{categoryLabel(t, has, quiz.categoryCode, quiz.categoryName)}</span>
        {tags}
      </div>
      <h3>{quiz.title}</h3>
      <p className="desc">{quiz.description}</p>
      <div className="quiz-meta">
        <span>{tp('plural.questions', quiz.questionCount)}</span>
        <span>{durationText(tp, quiz.durationSeconds)}</span>
        {meta}
      </div>
      <div className="quiz-card-foot">{footer}</div>
    </article>
  )
}
