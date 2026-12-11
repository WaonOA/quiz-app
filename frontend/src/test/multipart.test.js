import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
import { server } from './server'

test('the test fetch sends a multipart body with files to MSW', async () => {
  server.use(
    http.post('http://localhost:3000/x', async ({ request }) => {
      const d = await request.formData()
      return HttpResponse.json({ keys: [...d.keys()], quiz: await d.get('quiz').text() })
    }),
  )
  const body = new FormData()
  body.append('quiz', new Blob(['{"a":1}'], { type: 'application/json' }))
  body.append('image-1', new File(['png'], 'p.png', { type: 'image/png' }))
  const r = await fetch('http://localhost:3000/x', { method: 'POST', body })
  expect(await r.json()).toEqual({ keys: ['quiz', 'image-1'], quiz: '{"a":1}' })
})
