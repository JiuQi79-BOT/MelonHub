import { test } from 'node:test'
import assert from 'node:assert/strict'
import { textContent } from './vue-fixture.mjs'
import { HTTP_FAILURE, EMPTY_RESULT, setup, settle } from './management-workflows-fixture.mjs'

const AUDIT = '/admin/audit'
const RUNTIME = AUDIT + '/runtime'

const RUNTIME_BASE_QUERY = { requestId: undefined, actorId: undefined, from: undefined, to: undefined, page: 1, size: 100 }
const RUNTIME_INTERVAL = ['2026-01-31', '2026-02-01']
const RUNTIME_TRACE = 'x'.repeat(128)
const RUNTIME_QUERY = {
  ...RUNTIME_BASE_QUERY, requestId: RUNTIME_TRACE, actorId: 1,
  from: '2026-01-31T00:00:00+08:00', to: '2026-02-01T23:59:59.999+08:00',
}
const RUNTIME_ROW = { timestamp: '2026-02-01T00:00:00+08:00', layer: 'controller', className: 'AuditController', methodName: 'load', durationMs: 2 }

test('R37 运行日志提交上海时区的日期边界，显示可用、离线及错误状态', async t => {
  let result = { available: true, items: [RUNTIME_ROW] }
  const page = setup(t, 'Audit', { get: path => {
    if (path !== RUNTIME) return EMPTY_RESULT
    if (result instanceof Error) throw result
    return result
  } })
  await settle()
  page.label('a-button', '运行日志').props.onClick()
  await settle()
  const dialog = 'MongoDB 运行日志'
  const input = (type, props) => page.one(type, props, page.modal(dialog))
  const submit = () => input('a-form').props.onSubmit({ preventDefault() {} })
  assert.deepEqual(page.calls.at(-1), ['GET', RUNTIME, RUNTIME_BASE_QUERY])
  assert.deepEqual(input('a-table').props['data-source'], [RUNTIME_ROW])

  page.update(input('a-input', node => node.props.placeholder === 'X-Request-Id'), RUNTIME_TRACE + 'a')
  await submit()
  assert.deepEqual(page.calls.at(-1), ['GET', RUNTIME, RUNTIME_BASE_QUERY])
  assert.match(page.messages.at(-1)[1], /请求编号格式不正确/)

  page.update(input('a-input', node => node.props.placeholder === 'X-Request-Id'), ' ' + RUNTIME_TRACE + ' ')
  page.update(input('a-input-number'), RUNTIME_QUERY.actorId)
  page.update(input('a-range-picker'), RUNTIME_INTERVAL)
  result = { available: false, items: [] }
  await submit()
  await settle()
  assert.deepEqual(page.calls.at(-1), ['GET', RUNTIME, RUNTIME_QUERY])
  assert.match(textContent(page.modal(dialog)), /独立日志库未启用或暂时不可用/)
  assert.equal(page.all('a-table', undefined, page.modal(dialog)).length, 0)

  result = new Error(HTTP_FAILURE)
  await submit()
  assert.deepEqual(page.messages.at(-1), ['error', HTTP_FAILURE])
})
