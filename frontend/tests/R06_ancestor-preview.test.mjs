import { test } from 'node:test'
import assert from 'node:assert/strict'
import { derivedRolePermissions, permissions, parent, role, enabledApplications, ids } from './authorization-fixture.mjs'

test('V05: previews inherited permissions and ancestors while keeping explicit choices independent', () => {
  assert.deepEqual(ids(derivedRolePermissions(role, [parent], permissions, enabledApplications)), [1, 2, 3, 5, 6])
  const direct = { ...role, permissionIds: [3], parentIds: [] }
  assert.deepEqual(ids(derivedRolePermissions(direct, [], permissions, enabledApplications)), [1, 2])
  assert.deepEqual(direct.permissionIds, [3])
})
