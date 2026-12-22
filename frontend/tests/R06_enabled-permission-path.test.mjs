import { test } from 'node:test'
import assert from 'node:assert/strict'
import { derivedRolePermissions, permissions, parent, role, enabledApplications, ids } from './authorization-fixture.mjs'

test('V06/V17: excludes a permission unless an enabled same-application path reaches login', () => {
  const preview = (id, change) => ids(derivedRolePermissions(role, [parent],
    permissions.map(permission => permission.id === id ? { ...permission, ...change } : permission), enabledApplications))
  for (const id of [1, 2, 3]) assert.deepEqual(preview(id, { enabled: false }), [5, 6])
  assert.deepEqual(preview(2, { parentId: 3 }), [5, 6])
  assert.deepEqual(preview(2, { parentId: 5 }), [5, 6])
  assert.deepEqual(ids(derivedRolePermissions(role, [parent], permissions, new Set([1]))), [1, 2, 3])
})
