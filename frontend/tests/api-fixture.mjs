import { sourceLoader } from './vue-fixture.mjs'

const USERS = '/admin/users'

const TOKEN = 'fixture-token'

const UNAUTHORIZED = { code: 'UNAUTHORIZED' }

const { api, ApiError, session, get, send, errorText } = sourceLoader()('api.ts')

function setup(t) {
  const storage = new Map()
  const events = []
  t.mock.method(globalThis, 'fetch')
  globalThis.sessionStorage = {
    getItem: key => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
    removeItem: key => storage.delete(key),
  }
  globalThis.window = { dispatchEvent: event => events.push(event.type) }
  t.after(() => { delete globalThis.sessionStorage; delete globalThis.window })
  return events
}

function respondWith(body, status = 200, headers) {
  return body === null
    ? new Response(null, { status, headers })
    : Response.json(body, { status, headers })
}

export {
  USERS,
  TOKEN,
  session,
  get,
  send,
  setup,
  respondWith,
  api,
  ApiError,
  errorText,
  UNAUTHORIZED,
}
