import { createSSRApp } from 'vue'
import { renderToString } from 'vue/server-renderer'
import { sourceLoader } from './vue-fixture.mjs'

const USER_ROLE = 'USER_ROLE'
const ROLE_PERMISSION = 'ROLE_PERMISSION'
const CARDINALITY = 'CARDINALITY'
const EXCLUSION = 'MUTUAL_EXCLUSION'
const COMPANION = 'CO_OCCURRENCE'
const MAX_COUNT = 2_147_483_647
const MAX_ID = Number.MAX_SAFE_INTEGER
const VALID_RULES = [
  [USER_ROLE, CARDINALITY, { minimum: 0, maximum: MAX_COUNT }, /至少 0 个，最多 2147483647 个/],
  [USER_ROLE, CARDINALITY, { minimum: 1, maximum: 1 }, /至少 1 个，最多 1 个/],
  [ROLE_PERMISSION, CARDINALITY, { minimum: 1, maximum: 1 }, /至少 1 个，最多 1 个/],
  [USER_ROLE, CARDINALITY, { minimum: MAX_COUNT }, /至少 2147483647 个，不限上限/],
  [ROLE_PERMISSION, CARDINALITY, { maximum: 0, applicationId: MAX_ID }, /至少 0 个，最多 0 个/],
  [USER_ROLE, EXCLUSION, { leftRoleId: 1, rightRoleId: 2 }, /#1 与 #2 不能同时持有/],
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
  [USER_ROLE, CARDINALITY, { maximum: MAX_COUNT + 1 }, /数量须为非负整数/],
  [ROLE_PERMISSION, CARDINALITY, { maximum: MAX_COUNT + 1 }, /数量须为非负整数/],
  [USER_ROLE, CARDINALITY, { maximum: 0, applicationId: 0 }, /应用 ID 必须是正整数/],
  [ROLE_PERMISSION, CARDINALITY, { maximum: 0, applicationId: MAX_ID + 1 }, /应用 ID 必须是正整数/],
  [USER_ROLE, EXCLUSION, { leftRoleId: 0, rightRoleId: 2 }, /两个不同的正整数 ID/],
  [USER_ROLE, EXCLUSION, { leftRoleId: 2, rightRoleId: 2 }, /两个不同的正整数 ID/],
  [USER_ROLE, EXCLUSION, { leftRoleId: '1', rightRoleId: 2 }, /两个不同的正整数 ID/],
  [USER_ROLE, EXCLUSION, { leftRoleId: MAX_ID + 1, rightRoleId: 2 }, /两个不同的正整数 ID/],
  [ROLE_PERMISSION, EXCLUSION, { leftPermissionId: '1', rightPermissionId: 2 }, /两个不同的正整数 ID/],
  [ROLE_PERMISSION, COMPANION, { requiredPermissionId: 1 }, /两个不同的正整数 ID/],
  [USER_ROLE, COMPANION, { requiredRoleId: 1, companionRoleId: MAX_ID + 1 }, /两个不同的正整数 ID/],
]

const ALERT = /role="alert"/

const load = sourceLoader()
const render = (component, props) => renderToString(createSSRApp(load('components/' + component + '.vue').default, props))
const rule = (scope, type, params) => render('ConstraintSummary', { rule: { id: 1, enabled: true, scope, type, params } })

export {
  CARDINALITY,
  VALID_RULES,
  INVALID_RULES,
  ALERT,
  rule,
  render,
  MAX_ID,
}
