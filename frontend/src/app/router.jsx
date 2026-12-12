import { createBrowserRouter, Navigate } from 'react-router'
import { Layout } from '../layout/Layout'
import { AuthPage } from '../pages/AuthPage'
import { CardSetEditPage } from '../pages/CardSetEditPage'
import { CardSetPage } from '../pages/CardSetPage'
import { CardSetsPage } from '../pages/CardSetsPage'
import { ClassesPage } from '../pages/ClassesPage'
import { ClassPage } from '../pages/ClassPage'
import { DashboardPage } from '../pages/DashboardPage'
import { FlashcardsPage } from '../pages/FlashcardsPage'
import { GuestJoinPage } from '../pages/GuestJoinPage'
import { LearnPage } from '../pages/LearnPage'
import { LiveHostPage } from '../pages/LiveHostPage'
import { LivePlayerPage } from '../pages/LivePlayerPage'
import { MyAttemptsPage } from '../pages/MyAttemptsPage'
import { ForgotPasswordPage, ResetPasswordPage } from '../pages/PasswordResetPage'
import { ProfilePage } from '../pages/ProfilePage'
import { QuizBuilderPage } from '../pages/QuizBuilderPage'
import { ReviewPage } from '../pages/ReviewPage'
import { StatisticsPage } from '../pages/StatisticsPage'
import { StudentReportPage } from '../pages/StudentReportPage'
import { QuizResultPage } from '../pages/QuizResultPage'
import { QuizTakePage } from '../pages/QuizTakePage'
import { ErrorPage } from '../pages/ErrorPage'
import { WordImportPage } from '../pages/WordImportPage'
import { GuestOnly, RequireAuth, RequireRole } from '../routes/guards'

export const routes = [
  {
    element: <GuestOnly />,
    children: [
      { path: 'login', element: <AuthPage mode="login" /> },
      { path: 'register', element: <AuthPage mode="register" /> },
    ],
  },
  { path: 'join', element: <GuestJoinPage /> },
  { path: 'forgot', element: <ForgotPasswordPage /> },
  { path: 'reset', element: <ResetPasswordPage /> },
  {
    element: <Layout />,
    children: [
      { index: true, element: <Navigate to="/dashboard" replace /> },
      {
        element: <RequireAuth />,
        children: [
          { path: 'dashboard', element: <DashboardPage /> },
          { path: 'profile', element: <ProfilePage /> },
          { path: 'classes', element: <ClassesPage /> },
          { path: 'quizzes/:id/cards', element: <FlashcardsPage /> },
          { path: 'import', element: <WordImportPage /> },
          { path: 'sets', element: <CardSetsPage /> },
          { path: 'sets/new', element: <CardSetEditPage /> },
          { path: 'sets/:id', element: <CardSetPage /> },
          { path: 'sets/:id/edit', element: <CardSetEditPage /> },
          { path: 'sets/:id/learn', element: <LearnPage /> },
          {
            element: <RequireRole role="TEACHER" />,
            children: [
              { path: 'quizzes/new', element: <QuizBuilderPage /> },
              { path: 'quizzes/:id/edit', element: <QuizBuilderPage /> },
              { path: 'classes/:id', element: <ClassPage /> },
              { path: 'statistics', element: <StatisticsPage /> },
              { path: 'statistics/attempts/:id', element: <StudentReportPage /> },
              { path: 'live/:id/host', element: <LiveHostPage /> },
            ],
          },
          {
            element: <RequireRole role="STUDENT" />,
            children: [
              { path: 'quizzes/:id/take', element: <QuizTakePage /> },
              { path: 'attempts', element: <MyAttemptsPage /> },
              { path: 'review', element: <ReviewPage /> },
              { path: 'attempts/:id', element: <QuizResultPage /> },
              { path: 'live/:id/play', element: <LivePlayerPage /> },
            ],
          },
          { path: '*', element: <ErrorPage status={404} /> },
        ],
      },
    ],
  },
]

export function createAppRouter() {
  return createBrowserRouter(routes)
}
