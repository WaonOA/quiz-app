import { screen, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student } from '../test/renderApp'

const profile = (over = {}) => ({
  id: 1,
  fullName: 'Aru Teacher',
  role: 'TEACHER',
  avatar: '🦊',
  avatarImage: null,
  status: 'Teaching Java',
  bio: 'IITU lecturer.',
  cover: 'forest',
  memberSince: '2026-09-01T10:00:00',
  quizzes: [
    {
      id: 7,
      title: 'Java basics',
      description: 'd',
      categoryName: 'Programming',
      authorId: 1,
      authorName: 'Aru Teacher',
      questionCount: 10,
      durationSeconds: 300,
      status: 'PUBLISHED',
      publicQuiz: true,
      flashcards: false,
    },
  ],
  cardSets: [
    {
      id: 3,
      title: 'Spring words',
      description: '',
      ownerId: 1,
      ownerName: 'Aru Teacher',
      mine: false,
      shared: true,
      cardCount: 12,
      learnedCount: 0,
    },
  ],
  ...over,
})

test('a public profile shows the cover, status, about, and the public quizzes and card sets', async () => {
  signIn(student)
  server.use(http.get('/api/v1/users/1', () => HttpResponse.json(profile())))
  renderApp('/users/1')
  expect(await screen.findByRole('heading', { level: 1, name: 'Aru Teacher' })).toBeInTheDocument()
  const hero = document.querySelector('.profile-hero')
  expect(hero).toHaveClass('cover-forest')
  expect(within(hero).getByText('Teaching Java')).toBeInTheDocument()
  expect(within(hero).getByText('Teacher')).toBeInTheDocument()
  expect(screen.getByText('IITU lecturer.')).toBeInTheDocument()
  expect(screen.getByText(/On the site since/)).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Quizzes (1)' })).toBeInTheDocument()
  expect(screen.getByText('Java basics')).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Card sets (1)' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: /Spring words/ })).toHaveAttribute('href', '/sets/3')
  expect(screen.queryByRole('link', { name: 'How others see it' })).toBeNull()
})

test('a profile with nothing public says so', async () => {
  signIn(student)
  server.use(
    http.get('/api/v1/users/1', () =>
      HttpResponse.json(profile({ status: null, bio: null, cover: null, quizzes: [], cardSets: [] })),
    ),
  )
  renderApp('/users/1')
  expect(await screen.findByText('Aru Teacher has no public quizzes or card sets yet.')).toBeInTheDocument()
  expect(document.querySelector('.profile-hero')).toHaveClass('cover-default')
})

test('the author of a catalog quiz links to their profile', async () => {
  signIn(student)
  server.use(
    http.get('/api/v1/quizzes', () =>
      HttpResponse.json({ items: profile().quizzes, page: 0, size: 12, totalItems: 1, totalPages: 1 }),
    ),
    http.get('/api/v1/categories', () => HttpResponse.json([])),
  )
  renderApp('/dashboard')
  const links = await screen.findAllByRole('link', { name: 'Aru Teacher' })
  expect(links[0]).toHaveAttribute('href', '/users/1')
})
