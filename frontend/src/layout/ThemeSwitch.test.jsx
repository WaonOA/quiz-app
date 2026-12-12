import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { renderApp } from '../test/renderApp'

test('the theme is switched and remembered', async () => {
  localStorage.setItem('quiz.lang', 'en')
  renderApp('/login')
  await userEvent.click(await screen.findByRole('button', { name: 'Switch to the dark theme' }))
  expect(document.documentElement.dataset.theme).toBe('dark')
  expect(localStorage.getItem('quiz.theme')).toBe('dark')
  await userEvent.click(screen.getByRole('button', { name: 'Switch to the light theme' }))
  expect(document.documentElement.dataset.theme).toBe('light')
})
