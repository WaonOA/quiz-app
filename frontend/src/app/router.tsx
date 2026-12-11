import { createBrowserRouter, Navigate, type RouteObject } from 'react-router'
import { Layout } from '../layout/Layout'
import { ErrorPage } from '../pages/ErrorPage'
import { Placeholder } from '../pages/Placeholder'
import { GuestOnly, RequireAuth, RequireRole } from '../routes/guards'

export const routes: RouteObject[] = [
  {
    element: <Layout />,
    children: [
      { index: true, element: <Navigate to="/dashboard" replace /> },
      {
        element: <GuestOnly />,
        children: [
          { path: 'login', element: <Placeholder title="Login" /> },
          { path: 'register', element: <Placeholder title="Register" /> },
        ],
      },
      {
        element: <RequireAuth />,
        children: [
          { path: 'dashboard', element: <Placeholder title="Dashboard" /> },
          {
            element: <RequireRole role="TEACHER" />,
            children: [
              { path: 'quizzes/new', element: <Placeholder title="New quiz" /> },
              { path: 'quizzes/:id/edit', element: <Placeholder title="Edit quiz" /> },
              { path: 'statistics', element: <Placeholder title="Statistics" /> },
              { path: 'live/:id/host', element: <Placeholder title="Live host" /> },
            ],
          },
          {
            element: <RequireRole role="STUDENT" />,
            children: [
              { path: 'quizzes/:id/take', element: <Placeholder title="Take quiz" /> },
              { path: 'attempts', element: <Placeholder title="My attempts" /> },
              { path: 'attempts/:id', element: <Placeholder title="Result" /> },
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
