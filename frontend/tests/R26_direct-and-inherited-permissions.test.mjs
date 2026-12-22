import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  PERMISSIONS,
  PARENT,
  ROLE,
  LEFT,
  ENABLED_APPLICATIONS,
  rolePermissionSources,
} from './authorization-fixture.mjs'

test('R26 取消直接勾选后继续显示继承来源，自动推导的上级保持独立', () => {
  const alternate = { ...PARENT, id: LEFT.id, permissionIds: [3] }
  const draft = { ...ROLE, parentIds: [PARENT.id, alternate.id], permissionIds: [3, 4] }
  const before = rolePermissionSources(draft, [PARENT, alternate], PERMISSIONS, ENABLED_APPLICATIONS)
  assert.equal(before.size, 6)
  assert.equal(before.get(3).direct, true)
  assert.deepEqual([...before.get(3).inheritedFrom].sort(), [PARENT.id, alternate.id])
  assert.deepEqual(before.get(2), { direct: false, inheritedFrom: [] })
  assert.deepEqual(before.get(4), { direct: true, inheritedFrom: [] })
  const after = rolePermissionSources({ ...draft, permissionIds: [] }, [PARENT, alternate], PERMISSIONS, ENABLED_APPLICATIONS)
  assert.equal(after.get(3).direct, false)
  assert.equal(after.get(3).inheritedFrom.length, 2)
  assert.equal(after.has(4), false)
  assert.equal(after.size, 5)
})
