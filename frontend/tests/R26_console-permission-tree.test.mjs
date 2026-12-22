import { test } from 'node:test'
import assert from 'node:assert/strict'
import { PERMISSIONS, permissionTree } from './authorization-fixture.mjs'

const CONSOLE_PERMISSIONS = [
  { ...PERMISSIONS[0], code: 'console.login' },
  { ...PERMISSIONS[1], kind: 'MENU', code: 'console.menu.org' },
  { ...PERMISSIONS[2], kind: 'PAGE', code: 'console.org' },
  { ...PERMISSIONS[3], code: 'org.view' },
  { ...PERMISSIONS[3], id: 7, enabled: false, code: 'org.manage' },
]

test('R26 内置控制台权限树保留编码及停用提示，并约束菜单和页面的直接勾选', () => {
  const flatten = tree => tree.flatMap(node => [node, ...flatten(node.children)])
  const builtin = flatten(permissionTree(CONSOLE_PERMISSIONS, true))
  assert.deepEqual(builtin.filter(node => node.disableCheckbox).map(node => node.key), [2, 3, 7])
  assert.deepEqual(builtin.map(node => node.code), CONSOLE_PERMISSIONS.map(node => node.code))
  assert.match(builtin.find(node => node.key === 7).title, /已停用/)
  const external = flatten(permissionTree(CONSOLE_PERMISSIONS))
  assert.ok(external.every(node => !node.disableCheckbox && node.code === undefined))
})
