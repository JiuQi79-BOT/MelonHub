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

const WRITE = { name: '甲', enabled: false }
const SEARCH = { name: '甲 & 乙', page: 0, enabled: false, empty: '', unset: undefined, nul: null }
const SEARCH_URL = '/api/admin/users?name=%E7%94%B2+%26+%E4%B9%99&page=0&enabled=false'

test('R26 GET 保留 0 和 false，写入正确发送 JSON 及当前会话', async t => {
  setup(t)
  const fetch = globalThis.fetch
  fetch.mock.mockImplementation(async () => respondWith(WRITE))
  assert.deepEqual(await get(USERS, SEARCH), WRITE)
  assert.equal(fetch.mock.calls[0].arguments[0], SEARCH_URL)
  assert.deepEqual(fetch.mock.calls[0].arguments[1].headers, { Accept: 'application/json' })

  session.save(TOKEN)
  assert.deepEqual(await send('PUT', USERS, WRITE), WRITE)
  const [url, options] = fetch.mock.calls[1].arguments
  assert.equal(url, '/api' + USERS)
  assert.equal(options.method, 'PUT')
  assert.deepEqual(JSON.parse(options.body), WRITE)
  assert.deepEqual(options.headers, { Accept: 'application/json', 'Content-Type': 'application/json', Authorization: 'Bearer ' + TOKEN })
})
