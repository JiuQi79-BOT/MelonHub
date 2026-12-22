import { test } from 'node:test'
import assert from 'node:assert/strict'
import { derivedRolePermissions, permissions, parent, role, enabledApplications } from './authorization-fixture.mjs'

test('V17: disabled roles contribute no permissions and stop inheritance through their parents', () => {
  const bridge = { id: 11, parentIds: [10], permissionIds: [4], enabled: false }
  assert.deepEqual(derivedRolePermissions({ ...role, parentIds: [11] }, [parent, bridge], permissions, enabledApplications), [])
  assert.deepEqual(derivedRolePermissions({ ...role, enabled: false }, [parent], permissions, enabledApplications), [])
})
