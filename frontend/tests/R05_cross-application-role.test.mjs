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

const DEPARTMENTS = [[1], [2, 3], []]

test('R05/R26 全局角色跨应用生效，调离全部部门时预览结果一致', () => {
  for (const departmentIds of DEPARTMENTS) {
    assert.deepEqual(indirectIds(rolePermissionSources({ ...ROLE, departmentIds }, [PARENT], PERMISSIONS, ENABLED_APPLICATIONS)), ENABLED_PERMISSIONS)
  }
})
