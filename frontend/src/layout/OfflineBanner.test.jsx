import { act, render, screen } from '@testing-library/react'
import { beforeEach, expect, test } from 'vitest'
import { I18nProvider } from '../i18n/I18nProvider'
import { OfflineBanner } from './OfflineBanner'

beforeEach(() => localStorage.setItem('quiz.lang', 'en'))

test('a lost connection is shown until it is back', () => {
  render(
    <I18nProvider>
      <OfflineBanner />
    </I18nProvider>,
  )
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  act(() => window.dispatchEvent(new Event('offline')))
  expect(screen.getByRole('alert')).toHaveTextContent('No internet connection')
  act(() => window.dispatchEvent(new Event('online')))
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})
