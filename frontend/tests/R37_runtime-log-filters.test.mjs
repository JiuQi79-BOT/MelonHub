import { test } from 'node:test'
import assert from 'node:assert/strict'
import { MAX_ID, ALERT, render } from './management-components-fixture.mjs'

const DATE = '2026-01-31'
const NEXT_DAY = '2026-02-01'
const VALID_FILTERS = [
  {}, { requestId: ' ' }, { requestId: 'a' }, { requestId: ' trace:test.1-2_3 ' },
  { requestId: 'a'.repeat(128) }, { actorId: 1 }, { actorId: MAX_ID },
  { range: [DATE, DATE] }, { range: [DATE, NEXT_DAY] },
]
const INVALID_FILTERS = [
  [{ requestId: 'a'.repeat(129) }, /请求编号格式不正确/],
  [{ requestId: 'a b' }, /请求编号格式不正确/],
  [{ requestId: '编号' }, /请求编号格式不正确/],
  [{ actorId: 0 }, /请输入正整数操作人 ID/],
  [{ actorId: -1 }, /请输入正整数操作人 ID/],
  [{ actorId: 1.5 }, /请输入正整数操作人 ID/],
  [{ actorId: MAX_ID + 1 }, /请输入正整数操作人 ID/],
  [{ range: [NEXT_DAY, DATE] }, /开始日期不能晚于结束日期/],
]

const STATUS = /role="status"/

const logs = (filters, available = true, busy = false) => render('RuntimeFilterStatus', {
  filters: { requestId: '', ...filters }, available, busy,
})

test('R37 日志筛选校验编号、操作人及日期，并区分加载、离线和校验错误', async () => {
  for (const filters of VALID_FILTERS) assert.doesNotMatch(await logs(filters), ALERT)
  for (const [filters, expected] of INVALID_FILTERS) {
    const html = await logs(filters)
    assert.match(html, ALERT)
    assert.match(html, expected)
  }
  assert.doesNotMatch(await logs({}, false, true), STATUS)
  assert.match(await logs({}, false), /role="status">独立日志库未启用或暂时不可用/)
  assert.doesNotMatch(await logs(INVALID_FILTERS[0][0], false), STATUS)
})
