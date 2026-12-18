import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { api } from '../api/client'
import { useAuth } from '../auth/AuthProvider'
import { PageStatus } from '../components/QueryStatus'
import { ProfileHero } from '../components/ProfileHero'
import { QuizCard } from '../components/QuizCard'
import { usePageTitle } from '../hooks/usePageTitle'
import { useI18n } from '../i18n/I18nProvider'
import { longDate } from '../utils/date'
import { SetCard } from './CardSetsPage'
import { CatalogFooter } from './DashboardPage'

/** Someone's public profile: the cover, about, and what they share with everyone. */
export function UserProfilePage() {
  const { t, lang } = useI18n()
  const { user } = useAuth()
  const { id } = useParams()
  const query = useQuery({ queryKey: ['user', id], queryFn: () => api(`/users/${id}`) })
  const person = query.data
  usePageTitle(person?.fullName ?? t('profile.title'))
  if (!person) return <PageStatus query={query} />
  const own = person.id === user.id
  const isStudent = user.role === 'STUDENT'
  return (
    <main className="container profile-page">
      <ProfileHero person={person} heading>
        {own && (
          <Link className="btn btn-secondary btn-sm" to="/profile">
            {t('user.edit')}
          </Link>
        )}
      </ProfileHero>
      <section className="panel profile-about">
        {person.bio && (
          <>
            <h2>{t('user.about')}</h2>
            <p className="profile-bio">{person.bio}</p>
          </>
        )}
        <p className="muted small">{t('user.since', longDate(lang, person.memberSince))}</p>
      </section>
      {person.quizzes.length === 0 && person.cardSets.length === 0 && (
        <p className="muted">{t('user.empty', person.fullName)}</p>
      )}
      {person.quizzes.length > 0 && (
        <section className="section">
          <h2 className="section-title">{t('user.quizzes', person.quizzes.length)}</h2>
          <div className="quiz-grid">
            {person.quizzes.map((quiz) => (
              <QuizCard
                key={quiz.id}
                quiz={quiz}
                footer={<CatalogFooter quiz={quiz} isStudent={isStudent} hideAuthor />}
              />
            ))}
          </div>
        </section>
      )}
      {person.cardSets.length > 0 && (
        <section className="section">
          <h2 className="section-title">{t('user.sets', person.cardSets.length)}</h2>
          <div className="quiz-grid">
            {person.cardSets.map((s) => (
              <SetCard key={s.id} set={s} />
            ))}
          </div>
        </section>
      )}
    </main>
  )
}
