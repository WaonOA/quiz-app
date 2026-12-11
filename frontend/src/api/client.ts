import { forceLogout, getAccess, getRefresh, setTokens } from '../auth/tokens'
import type { ApiErrorBody, ApiFieldError, AuthResponse } from './types'

const BASE = '/api/v1'

export class ApiError extends Error {
  readonly status: number
  readonly body: ApiErrorBody

  constructor(status: number, body: ApiErrorBody) {
    super(body.code)
    this.status = status
    this.body = body
  }
}

export function fieldError(error: unknown, field: string): ApiFieldError | undefined {
  return error instanceof ApiError ? error.body.fieldErrors.find((f) => f.field === field) : undefined
}

export type ApiInit = RequestInit & { json?: unknown }

function url(path: string): string {
  return new URL(BASE + path, window.location.origin).toString()
}

async function toError(response: Response): Promise<ApiError> {
  let body: ApiErrorBody
  try {
    body = (await response.json()) as ApiErrorBody
  } catch {
    body = { status: response.status, code: 'error.generic.text', args: [], fieldErrors: [] }
  }
  return new ApiError(response.status, {
    status: body.status ?? response.status,
    code: body.code ?? 'error.generic.text',
    args: body.args ?? [],
    fieldErrors: body.fieldErrors ?? [],
  })
}

function send(path: string, init: ApiInit): Promise<Response> {
  const { json, headers, ...rest } = init
  const h = new Headers(headers)
  const access = getAccess()
  if (access && !path.startsWith('/auth/')) h.set('Authorization', `Bearer ${access}`)
  let body = rest.body
  if (json !== undefined) {
    h.set('Content-Type', 'application/json')
    body = JSON.stringify(json)
  }
  return fetch(url(path), { ...rest, headers: h, body })
}

let refreshing: Promise<boolean> | null = null

/** Gets a new access token with the stored refresh token. Parallel callers share one request. */
export function refresh(): Promise<boolean> {
  if (!refreshing) {
    refreshing = (async () => {
      const token = getRefresh()
      if (!token) return false
      try {
        const response = await send('/auth/refresh', { method: 'POST', json: { refreshToken: token } })
        if (response.status === 400 || response.status === 401) {
          // The refresh token is invalid or was reused: the session is really over.
          forceLogout()
          return false
        }
        // A server or proxy error (backend restarting, 5xx, 429) is like being offline: keep the session.
        if (!response.ok) return false
        const data = (await response.json()) as AuthResponse
        setTokens(data.accessToken, data.refreshToken)
        return true
      } catch {
        return false
      }
    })().finally(() => {
      refreshing = null
    })
  }
  return refreshing
}

/** Calls the API under /api/v1. Throws ApiError for non-2xx; a 401 triggers one refresh and one retry. */
export async function api<T = unknown>(path: string, init: ApiInit = {}): Promise<T> {
  let response = await send(path, init)
  if (response.status === 401 && !path.startsWith('/auth/')) {
    if (!getRefresh()) forceLogout() // logged out in another tab
    else if (await refresh()) response = await send(path, init)
  }
  if (!response.ok) throw await toError(response)
  if (response.status === 204 || response.headers.get('Content-Length') === '0') return undefined as T
  const text = await response.text()
  return (text ? JSON.parse(text) : undefined) as T
}
