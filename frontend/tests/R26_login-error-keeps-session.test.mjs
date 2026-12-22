import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  TOKEN,
  UNAUTHORIZED,
  session,
  send,
  setup,
  respondWith,
} from './api-fixture.mjs'

const LOGIN_PATHS = ['/auth/login', '/auth/console/login', '/auth/console/login?source=test']

test('R26 登录返回 401 时原会话不变', async t => {
  const events = setup(t)
  globalThis.fetch.mock.mockImplementation(async () => respondWith(UNAUTHORIZED, 401))
  session.save(TOKEN)
  for (const path of LOGIN_PATHS) {
    await assert.rejects(send('POST', path), { status: 401, code: UNAUTHORIZED.code })
    assert.equal(session.token(), TOKEN, path)
    assert.deepEqual(events, [], path)
  }
})
