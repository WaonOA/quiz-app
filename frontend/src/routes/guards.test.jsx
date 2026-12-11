import { screen, waitFor } from '@testing-library/react'
import { expect, test } from 'vitest'
import { renderApp, signIn, student, teacher } from '../test/renderApp'

test('an anonymous visitor is sent to the login page', async () => {
  localStorage.setItem('quiz.lang', 'en')
  const { router } = renderApp('/statistics')
  await waitFor(() => expect(router.state.location.pathname).toBe('/login'))
})

test('a student opening a teacher page sees Access denied', async () => {
  signIn(student)
  renderApp('/statistics')
  expect(await screen.findByText('Access denied')).toBeInTheDocument()
})

test('a signed-in user on the login page goes to the dashboard', async () => {
  signIn(teacher)
  const { router } = renderApp('/login')
  await waitFor(() => expect(router.state.location.pathname).toBe('/dashboard'))
})

test('the root path opens the dashboard', async () => {
  signIn(teacher)
  const { router } = renderApp('/')
  await waitFor(() => expect(router.state.location.pathname).toBe('/dashboard'))
})

test('an unknown path shows Page not found', async () => {
  signIn(teacher)
  renderApp('/no/such/page')
  expect(await screen.findByText('Page not found')).toBeInTheDocument()
})
