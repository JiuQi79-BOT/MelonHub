import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  USERS,
  TOKEN,
  session,
  get,
  send,
  setup,
  respondWith,
} from './api-fixture.mjs'

test('R26 204 无正文，网络失败保留会话并返回可展示的错误', async t => {
  const events = setup(t)
  session.save(TOKEN)
  const fetch = globalThis.fetch
  fetch.mock.mockImplementationOnce(async () => respondWith(null, 204))
  fetch.mock.mockImplementationOnce(async () => { throw new Error('本地网络错误') }, 1)
  assert.equal(await send('DELETE', USERS), null)
  assert.equal(fetch.mock.calls[0].arguments[1].headers['Content-Type'], undefined)
  await assert.rejects(get(USERS), { name: 'Error', status: 0, code: 'NETWORK_ERROR' })
  assert.equal(session.token(), TOKEN)
  assert.deepEqual(events, [])
})
