import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createSSRApp } from 'vue'
import { renderToString } from 'vue/server-renderer'
import { sourceLoader } from './vue-test-helpers.mjs'

const USER_ROLE = 'USER_ROLE'
const ROLE_PERMISSION = 'ROLE_PERMISSION'
const CARDINALITY = 'CARDINALITY'
const EXCLUSION = 'MUTUAL_EXCLUSION'
const COMPANION = 'CO_OCCURRENCE'
const MAX_COUNT = 2_147_483_647
const MAX_ID = Number.MAX_SAFE_INTEGER
const VALID_RULES = [
  [USER_ROLE, CARDINALITY, { minimum: 0, maximum: MAX_COUNT }, /至少 0 个，最多 2147483647 个/],
  [ROLE_PERMISSION, CARDINALITY, { minimum: 1, maximum: 1 }, /至少 1 个，最多 1 个/],
  [USER_ROLE, CARDINALITY, { minimum: MAX_COUNT }, /至少 2147483647 个，不限上限/],
  [ROLE_PERMISSION, CARDINALITY, { maximum: 0, applicationId: MAX_ID }, /至少 0 个，最多 0 个/],
  [USER_ROLE, EXCLUSION, { leftRoleId: 1, rightRoleId: MAX_ID }, /#1 与 #9007199254740991 不能同时持有/],
  [ROLE_PERMISSION, EXCLUSION, { leftPermissionId: 2, rightPermissionId: 1 }, /#2 与 #1 不能同时持有/],
  [USER_ROLE, COMPANION, { requiredRoleId: 1, companionRoleId: 2 }, /持有 #1 须同时持有 #2/],
  [ROLE_PERMISSION, COMPANION, { requiredPermissionId: 2, companionPermissionId: 1 }, /持有 #2 须同时持有 #1/],
]
const INVALID_RULES = [
  [USER_ROLE, CARDINALITY, {}, /至少填写一个边界/],
  [USER_ROLE, CARDINALITY, { minimum: -1 }, /数量须为非负整数/],
  [ROLE_PERMISSION, CARDINALITY, { maximum: -1 }, /数量须为非负整数/],
  [USER_ROLE, CARDINALITY, { minimum: 1.5 }, /数量须为非负整数/],
  [ROLE_PERMISSION, CARDINALITY, { maximum: '1' }, /数量须为非负整数/],
  [USER_ROLE, CARDINALITY, { minimum: 3, maximum: 2 }, /最小值不能大于最大值/],
  [USER_ROLE, CARDINALITY, { minimum: MAX_COUNT + 1 }, /数量须为非负整数/],
  [ROLE_PERMISSION, CARDINALITY, { maximum: MAX_COUNT + 1 }, /数量须为非负整数/],
  [USER_ROLE, CARDINALITY, { maximum: 0, applicationId: 0 }, /应用 ID 必须是正整数/],
  [ROLE_PERMISSION, CARDINALITY, { maximum: 0, applicationId: MAX_ID + 1 }, /应用 ID 必须是正整数/],
  [USER_ROLE, EXCLUSION, { leftRoleId: 0, rightRoleId: 2 }, /两个不同的正整数 ID/],
  [USER_ROLE, EXCLUSION, { leftRoleId: 2, rightRoleId: 2 }, /两个不同的正整数 ID/],
  [ROLE_PERMISSION, EXCLUSION, { leftPermissionId: '1', rightPermissionId: 2 }, /两个不同的正整数 ID/],
  [ROLE_PERMISSION, COMPANION, { requiredPermissionId: 1 }, /两个不同的正整数 ID/],
  [USER_ROLE, COMPANION, { requiredRoleId: 1, companionRoleId: MAX_ID + 1 }, /两个不同的正整数 ID/],
]
const CONTACTS = [
  [{ name: '张<甲>', telephone: '' }, /张&lt;甲&gt;.*未登记/s],
  [{ name: '姓名', telephone: '010-00000000' }, /姓名.*010-00000000/s],
  [{ name: '姓&名', telephone: '号码<&>' }, /姓&amp;名.*号码&lt;&amp;&gt;/s],
]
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
const ALERT = /role="alert"/
const STATUS = /role="status"/

const load = sourceLoader()
const render = (component, props) => renderToString(createSSRApp(load('components/' + component + '.vue').default, props))
const rule = (scope, type, params) => render('ConstraintSummary', { rule: { id: 1, enabled: true, scope, type, params } })
const logs = (filters, available = true, busy = false) => render('RuntimeFilterStatus', {
  filters: { requestId: '', ...filters }, available, busy,
})

test('R35 约束摘要显示两类主体的基数边界、互斥和单向共现', async () => {
  for (const [scope, type, params, expected] of VALID_RULES) {
    const html = await rule(scope, type, params)
    assert.match(html, expected)
    assert.doesNotMatch(html, ALERT)
  }
})

test('R35 约束摘要拒绝无边界、非法整数、反向区间和无效关系端点', async () => {
  for (const [scope, type, params, expected] of INVALID_RULES) {
    const html = await rule(scope, type, params)
    assert.match(html, ALERT)
    assert.match(html, expected)
  }
})

test('R36 联系方式按文本显示姓名及号码，并对空号码显示未登记', async () => {
  for (const [contact, expected] of CONTACTS) {
    const html = await render('UserContact', contact)
    assert.match(html, expected)
    assert.match(html, /姓名.*电话号码/s)
  }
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
