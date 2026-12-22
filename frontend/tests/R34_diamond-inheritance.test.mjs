import { test } from 'node:test'
import assert from 'node:assert/strict'
import {
  PERMISSIONS,
  PARENT,
  ROLE,
  LEFT,
  ENABLED_APPLICATIONS,
  ENABLED_PERMISSIONS,
  rolePermissionSources,
  indirectIds,
} from './authorization-fixture.mjs'

const RIGHT = { ...LEFT, id: 12 }
const DIAMOND_CHILD = { ...ROLE, parentIds: [11, 12] }

test('R26/R34 菱形继承只计一次，保留任一完整路径仍可生效', () => {
  for (const parents of [[PARENT, LEFT, RIGHT], [PARENT, LEFT], [PARENT, RIGHT]]) {
    const result = rolePermissionSources(DIAMOND_CHILD, parents, PERMISSIONS, ENABLED_APPLICATIONS)
    assert.deepEqual(indirectIds(result), ENABLED_PERMISSIONS)
    assert.deepEqual(result.get(3).inheritedFrom, [PARENT.id])
  }
  assert.deepEqual(indirectIds(rolePermissionSources(DIAMOND_CHILD, [LEFT, RIGHT], PERMISSIONS, ENABLED_APPLICATIONS)), [])
})
