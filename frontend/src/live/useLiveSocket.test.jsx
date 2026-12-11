import { renderHook } from '@testing-library/react'
import { expect, test, vi } from 'vitest'

const created = []
vi.mock('@stomp/stompjs', () => ({
  Client: class {
    constructor(config) {
      created.push(config)
    }
    activate() {}
    deactivate() {}
  },
}))

const { useLiveSocket } = await import('./useLiveSocket')

test('the Live socket sends and expects heartbeats so a silently dropped connection is noticed', () => {
  renderHook(() => useLiveSocket({ '/topic/x': () => {} }, () => {}))
  expect(created[0].heartbeatOutgoing).toBe(10000)
  expect(created[0].heartbeatIncoming).toBe(10000)
})
