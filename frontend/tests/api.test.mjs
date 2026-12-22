import { test } from 'node:test'
import assert from 'node:assert/strict'
import { sourceLoader } from './vue-test-helpers.mjs'

const USERS = '/admin/users'
const LOGIN_PATHS = ['/auth/login', '/auth/console/login', '/auth/console/login?source=test']
const TOKEN = 'fixture-token'
const NEW_TOKEN = 'replacement-token'
const WRITE = { name: '甲', enabled: false }
const SEARCH = { name: '甲 & 乙', page: 0, enabled: false, empty: '', unset: undefined, nul: null }
const SEARCH_URL = '/api/admin/users?name=%E7%94%B2+%26+%E4%B9%99&page=0&enabled=false'
const UNAUTHORIZED = { code: 'UNAUTHORIZED' }
const REQUEST_ID = 'request-test-1'
const EXPIRED_EVENT = 'session-expired'
const ERROR_CASES = [
  { status: 400, body: { code: 'BAD_INPUT', message: '请输入姓名', requestId: REQUEST_ID }, code: 'BAD_INPUT', message: '请输入姓名', identifier: REQUEST_ID },
  { status: 403, body: { message: '禁止操作' }, code: 'HTTP_403', message: '禁止操作' },
  { status: 409, body: { code: 'CONSTRAINT_VIOLATION', message: '约束 #8、#9 不满足' }, code: 'CONSTRAINT_VIOLATION', message: '约束 #8、#9 不满足' },
  { status: 429, body: null, code: 'HTTP_429', message: '请求过于频繁，请稍后重试' },
  { status: 500, body: { message: '运行日志查询失败', requestId: 'ignored' }, headers: { 'X-Request-Id': REQUEST_ID }, code: 'HTTP_500', message: '运行日志查询失败', identifier: REQUEST_ID },
  { status: 503, body: null, headers: { 'Retry-After': '2' }, code: 'HTTP_503', message: '服务繁忙，请 2 秒后重试' },
  { status: 503, body: null, code: 'HTTP_503', message: '服务繁忙，请稍后重试' },
]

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

test('R26 请求出错保留状态、错误码、消息和跟踪号', async t => {
  const events = setup(t)
  session.save(TOKEN)
  for (const sample of ERROR_CASES) {
    globalThis.fetch.mock.mockImplementation(async () => respondWith(sample.body, sample.status, sample.headers))
    await assert.rejects(api(USERS), error => {
      assert.ok(error instanceof ApiError)
      assert.equal(error.status, sample.status)
      assert.equal(error.code, sample.code)
      assert.equal(error.requestId, sample.identifier)
      assert.equal(errorText(error), sample.identifier && sample.status >= 500
        ? sample.message + '（请求编号 ' + sample.identifier + '）'
        : sample.message)
      return true
    })
  }
  assert.equal(session.token(), TOKEN)
  assert.deepEqual(events, [])
})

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
