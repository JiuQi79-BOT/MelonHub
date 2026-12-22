import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  PERMISSIONS,
  PARENT,
  ROLE,
  ENABLED_APPLICATIONS,
  rolePermissionSources,
  indirectIds,
} from './authorization-fixture.mjs'

const BRIDGE = { id: 11, parentIds: [10], permissionIds: [4], enabled: false }

test('R26 停用角色不会提供权限，也不会经停用角色继续继承', () => {
  assert.deepEqual(indirectIds(rolePermissionSources({ ...ROLE, parentIds: [BRIDGE.id] }, [PARENT, BRIDGE], PERMISSIONS, ENABLED_APPLICATIONS)), [])
  assert.deepEqual(indirectIds(rolePermissionSources({ ...ROLE, enabled: false }, [PARENT], PERMISSIONS, ENABLED_APPLICATIONS)), [])
})
