import { test } from 'node:test'
import assert from 'node:assert/strict'
import { logs } from './management-components-fixture.mjs'

test('审计检索支持空筛选，拒绝编号、操作人和日期越界，提示离线', async () => {
  const show = (filters, available = true) => logs({ filters:{requestId:'',...filters}, busy:false, available })
  for (const filters of [{}, {requestId:'a'.repeat(128)}, {actorId:1}, {range:['2026-01-01','2026-01-01']}])
    assert.doesNotMatch(await show(filters), /role="alert"/)
  for (const filters of [{requestId:'a'.repeat(129)}, {requestId:'a b'}, {actorId:0}, {range:['2026-02-01','2026-01-01']}])
    assert.match(await show(filters), /role="alert"/)
  assert.match(await show({},false), /独立日志库未启用/)
})
