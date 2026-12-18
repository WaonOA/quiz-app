import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
import { server } from '../test/server'
import { renderApp, signIn, student } from '../test/renderApp'

test('the name in the top bar opens the profile, where the name can be changed', async () => {
  signIn(student)
  server.use(
    http.put('/api/v1/me/name', async ({ request }) => {
      const { fullName } = await request.json()
      return HttpResponse.json({ ...student, fullName: fullName.trim() })
    }),
    http.get('/api/v1/quizzes', () =>
      HttpResponse.json({ items: [], page: 0, size: 12, totalItems: 0, totalPages: 0 }),
    ),
    http.get('/api/v1/categories', () => HttpResponse.json([])),
  )
  renderApp('/dashboard')
  await userEvent.click(await screen.findByRole('link', { name: /Dana Student/ }))
  const name = await screen.findByLabelText('Full name')
  expect(name).toHaveValue('Dana Student')
  await userEvent.clear(name)
  await userEvent.type(name, 'Dana Nurlanova')
  await userEvent.click(screen.getByRole('button', { name: 'Save name' }))
  expect(await screen.findByText('Name saved.')).toBeInTheDocument()
  expect(within(document.querySelector('header')).getByText('Dana Nurlanova')).toBeInTheDocument()
})

test('a wrong current password is shown under its field; a right one keeps this tab signed in', async () => {
  signIn(student)
  server.use(
    http.post('/api/v1/me/password', async ({ request }) => {
      const body = await request.json()
      if (body.currentPassword !== 'password123') {
        return HttpResponse.json(
          {
            status: 400,
            code: 'validation.form.fixFields',
            args: [],
            fieldErrors: [{ field: 'currentPassword', code: 'validation.currentPassword.wrong', args: [] }],
          },
          { status: 400 },
        )
      }
      return HttpResponse.json({ accessToken: 'A2', refreshToken: 'R2', expiresIn: 900, user: student })
    }),
  )
  renderApp('/profile')
  await userEvent.type(await screen.findByLabelText('Current password'), 'nope-nope')
  await userEvent.type(screen.getByLabelText('New password'), 'brand-new-pass')
  await userEvent.click(screen.getByRole('button', { name: 'Change password' }))
  expect(await screen.findByText('The current password is wrong.')).toBeInTheDocument()
  expect(screen.getByLabelText('Current password')).toHaveClass('is-invalid')

  await userEvent.clear(screen.getByLabelText('Current password'))
  await userEvent.type(screen.getByLabelText('Current password'), 'password123')
  await userEvent.click(screen.getByRole('button', { name: 'Change password' }))
  expect(await screen.findByText('Password changed. Other devices have been signed out.')).toBeInTheDocument()
  expect(localStorage.getItem('quiz.refresh')).toBe('R2')
  expect(screen.getByLabelText('Current password')).toHaveValue('')
})

test('a chosen avatar is saved at once and shown instead of the initials', async () => {
  signIn(student)
  let sent = null
  server.use(
    http.put('/api/v1/me/avatar', async ({ request }) => {
      sent = await request.json()
      return HttpResponse.json({ ...student, avatar: sent.avatar })
    }),
  )
  renderApp('/profile')
  const fox = await screen.findByRole('button', { name: '🦊' })
  await userEvent.click(fox)
  await waitFor(() => expect(fox).toHaveAttribute('aria-pressed', 'true'))
  expect(sent).toEqual({ avatar: '🦊' })
})

test('the look of the profile: status, about and cover are saved and shown on the cover', async () => {
  signIn(student)
  let sent = null
  server.use(
    http.put('/api/v1/me/profile', async ({ request }) => {
      sent = await request.json()
      return HttpResponse.json({ ...student, ...sent })
    }),
  )
  renderApp('/profile')
  await userEvent.type(await screen.findByLabelText('Status'), 'Learning Java')
  await userEvent.type(screen.getByLabelText('About me'), 'IITU, 2nd year')
  expect(screen.getByText('14 / 300')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('radio', { name: 'Sunset' }))
  await userEvent.click(screen.getByRole('button', { name: 'Save profile' }))
  expect(await screen.findByText('Profile saved.')).toBeInTheDocument()
  expect(sent).toEqual({ status: 'Learning Java', bio: 'IITU, 2nd year', cover: 'sunset' })
  const hero = document.querySelector('.profile-hero')
  expect(hero).toHaveClass('cover-sunset')
  expect(within(hero).getByText('Learning Java')).toBeInTheDocument()
  expect(within(hero).getByRole('link', { name: 'How others see it' })).toHaveAttribute('href', '/users/2')
})

test('an own picture is uploaded, shown instead of the avatar, and can be removed', async () => {
  signIn(student)
  server.use(
    http.post('/api/v1/me/avatar-image', async ({ request }) => {
      const file = (await request.formData()).get('file')
      expect(file).toBeTruthy()
      return HttpResponse.json({ ...student, avatarImage: '/uploads/me.png' })
    }),
    http.delete('/api/v1/me/avatar-image', () => HttpResponse.json({ ...student, avatarImage: null })),
  )
  renderApp('/profile')
  const input = await screen.findByLabelText('Upload a picture')
  await userEvent.upload(input, new File(['png'], 'me.png', { type: 'image/png' }))
  await waitFor(() =>
    expect(document.querySelector('header img.avatar-image')).toHaveAttribute('src', '/uploads/me.png'),
  )
  await userEvent.click(screen.getByRole('button', { name: 'Remove picture' }))
  await waitFor(() => expect(document.querySelector('header img.avatar-image')).toBeNull())
})
