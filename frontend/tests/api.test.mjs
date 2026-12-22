import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  USERS,
  TOKEN,
  UNAUTHORIZED,
  api,
  session,
  setup,
  respondWith,
} from './api-fixture.mjs'

const NEW_TOKEN = 'replacement-token'

const EXPIRED_EVENT = 'session-expired'

test('R26 并发 401 只清除发起请求时仍在使用的会话', async t => {
  const events = setup(t)
  const replies = []
  globalThis.fetch.mock.mockImplementation(() => new Promise(resolve => { replies.push(resolve) }))
  session.save(TOKEN)
  const oldRequest = api(USERS)
  session.save(NEW_TOKEN)
  const current = api(USERS)
  const parallel = api(USERS)
  replies.shift()(respondWith(UNAUTHORIZED, 401))
  await assert.rejects(oldRequest, { status: 401, code: UNAUTHORIZED.code })
  assert.equal(session.token(), NEW_TOKEN)
  assert.deepEqual(events, [])
  const sameSession = [assert.rejects(current, { status: 401 }), assert.rejects(parallel, { status: 401 })]
  replies.shift()(respondWith(UNAUTHORIZED, 401))
  replies.shift()(respondWith(UNAUTHORIZED, 401))
  await Promise.all(sameSession)
  assert.equal(session.token(), null)
  assert.deepEqual(events, [EXPIRED_EVENT])
})
