import { screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { beforeEach, expect, test, vi } from 'vitest'
import { isLocalHost } from '../utils/host'
import { server } from '../test/server'
import { renderApp, signIn, teacher } from '../test/renderApp'

vi.mock('../live/useLiveSocket', () => ({ useLiveSocket: () => ({ status: 'connected', send: () => true }) }))

beforeEach(() => localStorage.setItem('quiz.lang', 'en'))

test('the lobby shows a QR code of the join link and warns that phones cannot open localhost', async () => {
  signIn(teacher)
  server.use(
    http.get('/api/v1/live/5/host', () => HttpResponse.json({ sessionId: 5, quizTitle: 'Lesson', pin: '123456' })),
  )
  renderApp('/live/5/host')
  const code = await screen.findByRole('img', { name: 'QR code for joining the game' })
  expect(code.querySelector('path').getAttribute('d').length).toBeGreaterThan(1000)
  expect(screen.getByRole('link', { name: /\/join\?pin=123456$/ })).toBeInTheDocument()
  expect(screen.getByText(/opens only on this computer/)).toBeInTheDocument()
})

test('only loopback names count as this computer', () => {
  expect(['localhost', '127.0.0.1', '[::1]'].every(isLocalHost)).toBe(true)
  expect(['192.168.1.5', 'quiz.kz'].some(isLocalHost)).toBe(false)
})
