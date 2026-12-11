import { createBrowserRouter, Navigate, type RouteObject } from 'react-router'
import { Layout } from '../layout/Layout'
import { AuthPage } from '../pages/AuthPage'
import { DashboardPage } from '../pages/DashboardPage'
import { QuizBuilderPage } from '../pages/QuizBuilderPage'
import { QuizResultPage } from '../pages/QuizResultPage'
import { QuizTakePage } from '../pages/QuizTakePage'
import { ErrorPage } from '../pages/ErrorPage'
import { Placeholder } from '../pages/Placeholder'
import { GuestOnly, RequireAuth, RequireRole } from '../routes/guards'

export const routes: RouteObject[] = [
  {
    element: <GuestOnly />,
    children: [
      { path: 'login', element: <AuthPage mode="login" /> },
      { path: 'register', element: <AuthPage mode="register" /> },
    ],
  },
  {
    element: <Layout />,
    children: [
      { index: true, element: <Navigate to="/dashboard" replace /> },
      {
        element: <RequireAuth />,
        children: [
          { path: 'dashboard', element: <DashboardPage /> },
          {
            element: <RequireRole role="TEACHER" />,
            children: [
              { path: 'quizzes/new', element: <QuizBuilderPage /> },
              { path: 'quizzes/:id/edit', element: <QuizBuilderPage /> },
              { path: 'statistics', element: <Placeholder title="Statistics" /> },
              { path: 'live/:id/host', element: <Placeholder title="Live host" /> },
            ],
          },
          {
            element: <RequireRole role="STUDENT" />,
            children: [
              { path: 'quizzes/:id/take', element: <QuizTakePage /> },
              { path: 'attempts', element: <Placeholder title="My attempts" /> },
              { path: 'attempts/:id', element: <QuizResultPage /> },
              { path: 'live/:id/play', element: <Placeholder title="Live player" /> },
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
