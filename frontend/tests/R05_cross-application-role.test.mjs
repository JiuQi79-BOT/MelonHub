import { test } from 'node:test'
import assert from 'node:assert/strict'
import { derivedRolePermissions, permissions, parent, role, enabledApplications, ids } from './authorization-fixture.mjs'

test('全局角色跨应用生效，调离全部部门不会改变权限预览', () => {
  const expected = [1, 2, 3, 5, 6]
  for (const departmentIds of [[1], [2, 3], []]) {
    assert.deepEqual(ids(derivedRolePermissions({ ...role, departmentIds }, [parent], permissions, enabledApplications)), expected)
  }
})
