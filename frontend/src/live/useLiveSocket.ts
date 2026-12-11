import { Client } from '@stomp/stompjs'
import { useCallback, useEffect, useRef, useState } from 'react'
import { refresh } from '../api/client'
import { getAccess } from '../auth/tokens'

export type ConnectionStatus = 'connecting' | 'connected' | 'reconnecting'

function brokerUrl(): string {
  const scheme = window.location.protocol === 'https:' ? 'wss' : 'ws'
  return `${scheme}://${window.location.host}/ws-api`
}

/**
 * STOMP over /ws-api with the access token in the CONNECT headers. Reconnects every 2 s; before each
 * (re)connect it makes sure a token exists (refreshing it after a rejected CONNECT). `handlers` maps a
 * destination to a handler of its parsed JSON body; `onConnect` runs after every (re)connect.
 */
export function useLiveSocket(
  handlers: Record<string, (body: never) => void>,
  onConnect: (send: (destination: string, body?: object) => boolean) => void,
) {
  const [status, setStatus] = useState<ConnectionStatus>('connecting')
  const clientRef = useRef<Client | null>(null)
  const handlersRef = useRef(handlers)
  handlersRef.current = handlers
  const onConnectRef = useRef(onConnect)
  onConnectRef.current = onConnect

  const send = useCallback((destination: string, body: object = {}) => {
    const client = clientRef.current
    if (!client?.connected) return false
    client.publish({ destination, body: JSON.stringify(body) })
    return true
  }, [])

  const destinations = Object.keys(handlers).join('|')

  useEffect(() => {
    let tokenRejected = false
    const client = new Client({
      brokerURL: brokerUrl(),
      reconnectDelay: 2000,
      heartbeatIncoming: 0,
      heartbeatOutgoing: 0,
      debug: () => {},
    })
    client.beforeConnect = async () => {
      if (tokenRejected || !getAccess()) await refresh()
      tokenRejected = false
      client.connectHeaders = { Authorization: `Bearer ${getAccess() ?? ''}` }
    }
    client.onConnect = () => {
      setStatus('connected')
      for (const destination of destinations.split('|')) {
        client.subscribe(destination, (message) => {
          try {
            handlersRef.current[destination]?.(JSON.parse(message.body) as never)
          } catch (e) {
            console.error('Live message handler failed', destination, e)
          }
        })
      }
      onConnectRef.current(send)
    }
    client.onWebSocketClose = () => setStatus('reconnecting')
    client.onStompError = (frame) => {
      // A rejected CONNECT usually means the access token expired: get a fresh one next time.
      tokenRejected = true
      setStatus('reconnecting')
      console.warn('STOMP error', frame.headers?.message)
    }
    clientRef.current = client
    client.activate()
    return () => {
      clientRef.current = null
      void client.deactivate()
    }
  }, [destinations, send])

  return { status, send }
}
