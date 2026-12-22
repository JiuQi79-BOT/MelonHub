import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  ORDERS,
  PERMISSIONS,
  PARENT,
  ROLE,
  ENABLED_APPLICATIONS,
  rolePermissionSources,
  indirectIds,
} from './authorization-fixture.mjs'

const BAD_PATHS = [
  [1, { enabled: false }], [2, { enabled: false }], [3, { enabled: false }], [2, { parentId: 3 }],
  [2, { parentId: 5 }], [2, { parentId: 999 }], [2, { parentId: null }],
]

test('R26 只有同应用启用的完整登录路径可生效', () => {
  for (const [id, change] of BAD_PATHS) {
    const permissions = PERMISSIONS.map(permission => permission.id === id ? { ...permission, ...change } : permission)
    assert.deepEqual(indirectIds(rolePermissionSources(ROLE, [PARENT], permissions, ENABLED_APPLICATIONS)), [5, 6])
  }
  assert.deepEqual(indirectIds(rolePermissionSources(ROLE, [PARENT], PERMISSIONS, new Set([ORDERS.id]))), [1, 2, 3])
})
