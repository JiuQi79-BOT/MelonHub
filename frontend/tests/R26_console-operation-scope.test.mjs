import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createPinia } from 'pinia'
import { sourceLoader } from './vue-fixture.mjs'
import { FULL, APP_OPERATOR, ORG_OPERATOR, AUDITOR } from './console-routing-fixture.mjs'

const APP_SCOPE_CHECKS = [
  ['org.view', 7, undefined, true],
  ['org.view', 8, undefined, false],
  ['user.credentials', 7, undefined, false],
  ['org.view', undefined, undefined, true],
]
const DEPARTMENT_SCOPE_CHECKS = [
  ['user.status', undefined, 2, true],
  ['user.status', undefined, 3, false],
  ['user.status', undefined, null, false],
  ['role.manage', undefined, 2, false],
]
const OWNERSHIP = [
  [FULL, [], true],
  [ORG_OPERATOR, [], false],
  [ORG_OPERATOR, [2], true],
  [ORG_OPERATOR, [2, 3], false],
  [AUDITOR, [2], false],
]

test('R26 控制台动作同时核对功能、应用和组织范围', () => {
  const hub = sourceLoader()('store.ts').useHub(createPinia())
  assert.equal(hub.can('org.view'), false)
  for (const [principal, cases] of [[APP_OPERATOR, APP_SCOPE_CHECKS], [ORG_OPERATOR, DEPARTMENT_SCOPE_CHECKS]]) {
    hub.signIn(principal)
    for (const [fn, app, department, expected] of cases) {
      assert.equal(hub.can(fn, app, department), expected)
      assert.equal(hub.denial(fn, app, department) === '', expected)
    }
  }
  for (const [principal, departments, expected] of OWNERSHIP) {
    hub.signIn(principal)
    assert.equal(hub.canManageUser(departments), expected)
  }
})
