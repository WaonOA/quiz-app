import { render, screen } from '@testing-library/react'
import { expect, test } from 'vitest'
import App from './App'

test('renders the !Quiz logo', () => {
  render(<App />)
  expect(screen.getByText('Quiz').closest('.logo')).toBeInTheDocument()
})
