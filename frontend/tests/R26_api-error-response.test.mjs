import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  USERS,
  TOKEN,
  api,
  ApiError,
  session,
  errorText,
  setup,
  respondWith,
} from './api-fixture.mjs'

const REQUEST_ID = 'request-test-1'

const ERROR_CASES = [
  { status: 400, body: { code: 'BAD_INPUT', message: '请输入姓名', requestId: REQUEST_ID }, code: 'BAD_INPUT', message: '请输入姓名', identifier: REQUEST_ID },
  { status: 403, body: { message: '禁止操作' }, code: 'HTTP_403', message: '禁止操作' },
  { status: 409, body: { code: 'CONSTRAINT_VIOLATION', message: '约束 #8、#9 不满足' }, code: 'CONSTRAINT_VIOLATION', message: '约束 #8、#9 不满足' },
  { status: 429, body: null, code: 'HTTP_429', message: '请求过于频繁，请稍后重试' },
  { status: 500, body: { message: '运行日志查询失败', requestId: 'ignored' }, headers: { 'X-Request-Id': REQUEST_ID }, code: 'HTTP_500', message: '运行日志查询失败', identifier: REQUEST_ID },
  { status: 503, body: null, headers: { 'Retry-After': '2' }, code: 'HTTP_503', message: '服务繁忙，请 2 秒后重试' },
  { status: 503, body: null, code: 'HTTP_503', message: '服务繁忙，请稍后重试' },
]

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
