import { test } from 'node:test'
import assert from 'node:assert/strict'
import { derivedRolePermissions, permissions, parent, role, enabledApplications, ids } from './authorization-fixture.mjs'

test('菱形继承只计一次，撤掉一条路径后另一路仍可生效', () => {
  const left = { id: 11, enabled: true, permissionIds: [], parentIds: [10] }
  const right = { ...left, id: 12 }
  const child = { ...role, parentIds: [11, 12] }
  for (const parents of [[parent, left, right], [parent, left]]) {
    assert.deepEqual(ids(derivedRolePermissions(child, parents, permissions, enabledApplications)), [1, 2, 3, 5, 6])
  }
  assert.deepEqual(derivedRolePermissions(child, [left, right], permissions, enabledApplications), [])
})
