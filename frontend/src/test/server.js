import { setupServer } from 'msw/node'

/** API mock for tests; each test adds its handlers with server.use(...). */
export const server = setupServer()
