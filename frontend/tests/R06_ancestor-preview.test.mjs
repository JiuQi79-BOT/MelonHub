import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  PERMISSIONS,
  PARENT,
  ROLE,
  ENABLED_APPLICATIONS,
  ENABLED_PERMISSIONS,
  rolePermissionSources,
  indirectIds,
} from './authorization-fixture.mjs'

test('R26 预览区分继承、直接授权和自动推导，且保留直接勾选', () => {
  assert.deepEqual(indirectIds(rolePermissionSources(ROLE, [PARENT], PERMISSIONS, ENABLED_APPLICATIONS)), ENABLED_PERMISSIONS)
  const direct = { ...ROLE, permissionIds: [3], parentIds: [] }
  assert.deepEqual(indirectIds(rolePermissionSources(direct, [], PERMISSIONS, ENABLED_APPLICATIONS)), [1, 2])
  assert.deepEqual(direct.permissionIds, [3])
})
