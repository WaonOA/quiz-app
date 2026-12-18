import { lazy } from 'react'
import { createBrowserRouter, Navigate } from 'react-router'
import { Layout } from '../layout/Layout'
import { AuthPage } from '../pages/AuthPage'
import { CardSetPage } from '../pages/CardSetPage'
import { CardSetsPage } from '../pages/CardSetsPage'
import { ClassesPage } from '../pages/ClassesPage'
import { DashboardPage } from '../pages/DashboardPage'
import { SearchPage } from '../pages/SearchPage'
import { FlashcardsPage } from '../pages/FlashcardsPage'
import { GuestJoinPage } from '../pages/GuestJoinPage'
import { LearnPage } from '../pages/LearnPage'
import { MyAttemptsPage } from '../pages/MyAttemptsPage'
import { ForgotPasswordPage, ResetPasswordPage } from '../pages/PasswordResetPage'
import { UserProfilePage } from '../pages/UserProfilePage'
import { ProfilePage } from '../pages/ProfilePage'
import { ReviewPage } from '../pages/ReviewPage'
import { QuizResultPage } from '../pages/QuizResultPage'
import { QuizTakePage } from '../pages/QuizTakePage'
import { CrashPage } from '../pages/CrashPage'
import { ErrorPage } from '../pages/ErrorPage'
import { GuestOnly, RequireAuth, RequireRole } from '../routes/guards'

// Loaded when they are opened: a student on a phone does not need the quiz editor.
const ClassPage = lazy(() => import('../pages/ClassPage').then((m) => ({ default: m.ClassPage })))
const LiveHostPage = lazy(() => import('../pages/LiveHostPage').then((m) => ({ default: m.LiveHostPage })))
const LivePlayerPage = lazy(() => import('../pages/LivePlayerPage').then((m) => ({ default: m.LivePlayerPage })))
const QuizBuilderPage = lazy(() => import('../pages/QuizBuilderPage').then((m) => ({ default: m.QuizBuilderPage })))
const StatisticsPage = lazy(() => import('../pages/StatisticsPage').then((m) => ({ default: m.StatisticsPage })))
const StudentReportPage = lazy(() =>
  import('../pages/StudentReportPage').then((m) => ({ default: m.StudentReportPage })),
)
const QuizPrintPage = lazy(() => import('../pages/QuizPrintPage').then((m) => ({ default: m.QuizPrintPage })))
const CardSetEditPage = lazy(() => import('../pages/CardSetEditPage').then((m) => ({ default: m.CardSetEditPage })))

const pages = [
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
          { path: 'search', element: <SearchPage /> },
          { path: 'profile', element: <ProfilePage /> },
          { path: 'users/:id', element: <UserProfilePage /> },
          { path: 'classes', element: <ClassesPage /> },
          { path: 'quizzes/:id/cards', element: <FlashcardsPage /> },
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
              { path: 'quizzes/:id/print', element: <QuizPrintPage /> },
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

export const routes = [{ errorElement: <CrashPage />, children: pages }]

export function createAppRouter() {
  return createBrowserRouter(routes)
}
