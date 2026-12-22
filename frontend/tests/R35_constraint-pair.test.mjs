import { test } from 'node:test'
import assert from 'node:assert/strict'
import { renderRule, rule } from './management-components-fixture.mjs'

test('角色互斥与权限共现区分两个方向和不同编号', async () => {
  const pair = (a,b) => renderRule({rule:{scope:'USER_ROLE',type:'MUTUAL_EXCLUSION',params:{leftRoleId:a,rightRoleId:b}}})
  for (const value of [0, 2, '1', Number.MAX_SAFE_INTEGER + 1]) assert.match(await pair(value,2), /role="alert"/)
  assert.match(await pair(1,2), /不能同时持有/)
  assert.match(await renderRule({rule:{scope:'ROLE_PERMISSION',type:'CO_OCCURRENCE',
    params:{requiredPermissionId:2,companionPermissionId:1}}}), /持有 #2 须同时持有 #1/)
})
