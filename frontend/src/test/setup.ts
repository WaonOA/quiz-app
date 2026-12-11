import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterAll, afterEach, beforeAll } from 'vitest'
import { File as NodeFile } from 'node:buffer'
import { server } from './server'

// Node's fetch cannot send jsdom's FormData with files (the body length comes out wrong), while a
// browser sends its own FormData natively. In tests only, rebuild such a body with Node's classes.
const NodeFormData = (await new Response(new URLSearchParams('a=1')).formData()).constructor as typeof FormData
// MSW parses multipart bodies with Node's parser, which builds files with the global File: it must be Node's.
globalThis.File = NodeFile as unknown as typeof File

function sendableFetch(nodeFetch: typeof fetch): typeof fetch {
  return async (input, init) => {
  if (init?.body instanceof FormData) {
    const body = new NodeFormData()
    for (const [name, value] of init.body.entries()) {
      if (typeof value === 'string') {
        body.append(name, value)
      } else {
        const file = value instanceof NodeFile ? value : new NodeFile([await readBlob(value)], value.name || 'blob', { type: value.type })
        body.append(name, file as unknown as Blob)
      }
    }
    return nodeFetch(input, { ...init, body })
  }
  return nodeFetch(input, init)
  }
}

function readBlob(blob: Blob): Promise<ArrayBuffer> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(reader.result as ArrayBuffer)
    reader.onerror = () => reject(reader.error)
    reader.readAsArrayBuffer(blob)
  })
}


beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' })
  // After listen: MSW reads the request body itself, so it must already be Node's FormData.
  globalThis.fetch = sendableFetch(globalThis.fetch)
})
afterEach(() => {
  server.resetHandlers()
  cleanup()
  localStorage.clear()
})
afterAll(() => server.close())
