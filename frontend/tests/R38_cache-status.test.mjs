import { test } from 'node:test'
import assert from 'node:assert/strict'
import { HTTP_FAILURE, setup, settle } from './management-workflows-fixture.mjs'

const STATUS_PATH = '/admin/system/status'
const HEALTH_BASE = { version: 'fixture', uptimeSeconds: 60, javaVersion: '17', databaseLatencyMs: 1, database: 'UP' }
const HEALTH_STATES = [
  [{ ...HEALTH_BASE, cache: 'UP', rateLimit: 'GLOBAL' }, '正常', 'success'],
  [{ ...HEALTH_BASE, cache: 'DOWN', rateLimit: 'GLOBAL_DEGRADED' }, '不可用（已回退数据库校验）', 'warning'],
  [{ ...HEALTH_BASE, cache: 'RECOVERING', rateLimit: 'GLOBAL_DEGRADED' }, '恢复中（暂用数据库校验）', 'processing'],
  [{ ...HEALTH_BASE, cache: 'DISABLED', rateLimit: 'LOCAL' }, '未启用', 'default'],
]

test('R38 状态页区分缓存正常、降级回库、恢复中与禁用，并显示读取错误', async t => {
  let result = HEALTH_STATES[0][0]
  const page = setup(t, 'Status', { get: () => {
    if (result instanceof Error) throw result
    return result
  } })
  await settle()
  const refresh = () => page.label('a-button', '刷新').props.onClick()
  for (const [data, label, status] of HEALTH_STATES) {
    result = data
    await refresh()
    await settle()
    assert.deepEqual(page.calls.at(-1), ['GET', STATUS_PATH, undefined])
    assert.equal(page.one('a-badge', node => node.props.text === label).props.status, status)
    if (data.rateLimit === 'GLOBAL_DEGRADED') {
      assert.equal(page.one('a-badge', node => node.props.text === '全局配置，Redis 降级').props.status, 'warning')
    }
  }
  result = { ...HEALTH_STATES[1][0], database: 'DOWN' }
  await refresh()
  await settle()
  assert.equal(page.one('a-alert', node => node.props.message === '数据库不可用').props.type, 'error')
  result = new Error(HTTP_FAILURE)
  await refresh()
  await settle()
  assert.equal(page.one('a-alert', node => node.props.message === HTTP_FAILURE).props.type, 'error')
})
