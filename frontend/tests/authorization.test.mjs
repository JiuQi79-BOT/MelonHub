import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import ts from 'typescript'

const source = await readFile(new URL('../src/authorization.ts', import.meta.url), 'utf8')
const { outputText } = ts.transpileModule(source, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext } })
const { derivedRolePermissions } = await import(`data:text/javascript;base64,${Buffer.from(outputText).toString('base64')}`)

const permissions = [
  { id: 1, kind: 'LOGIN', parentId: null, applicationId: 1, enabled: true },
  { id: 2, kind: 'PAGE', parentId: 1, applicationId: 1, enabled: true },
  { id: 3, kind: 'BUTTON', parentId: 2, applicationId: 1, enabled: true },
  { id: 4, kind: 'BUTTON', parentId: 2, applicationId: 1, enabled: true },
  { id: 5, kind: 'LOGIN', parentId: null, applicationId: 2, enabled: true },
  { id: 6, kind: 'BUTTON', parentId: 5, applicationId: 2, enabled: true },
]
const parent = { id: 10, permissionIds: [3, 6], parentIds: [], enabled: true }
const role = { permissionIds: [], parentIds: [10], enabled: true }
const enabledApplications = new Set([1, 2])
const ids = permissions => permissions.map(permission => permission.id).sort()

test('V05: previews inherited permissions and ancestors while keeping explicit choices independent', () => {
  assert.deepEqual(ids(derivedRolePermissions(role, [parent], permissions, enabledApplications)), [1, 2, 3, 5, 6])
  const direct = { ...role, permissionIds: [3], parentIds: [] }
  assert.deepEqual(ids(derivedRolePermissions(direct, [], permissions, enabledApplications)), [1, 2])
  assert.deepEqual(direct.permissionIds, [3])
})

test('V06/V17: excludes a permission unless an enabled same-application path reaches login', () => {
  const preview = (id, change) => ids(derivedRolePermissions(role, [parent],
    permissions.map(permission => permission.id === id ? { ...permission, ...change } : permission), enabledApplications))
  for (const id of [1, 2, 3]) assert.deepEqual(preview(id, { enabled: false }), [5, 6])
  assert.deepEqual(preview(2, { parentId: 3 }), [5, 6])
  assert.deepEqual(preview(2, { parentId: 5 }), [5, 6])
  assert.deepEqual(ids(derivedRolePermissions(role, [parent], permissions, new Set([1]))), [1, 2, 3])
})

test('V17: disabled roles contribute no permissions and stop inheritance through their parents', () => {
  const bridge = { id: 11, parentIds: [10], permissionIds: [4], enabled: false }
  assert.deepEqual(derivedRolePermissions({ ...role, parentIds: [11] }, [parent, bridge], permissions, enabledApplications), [])
  assert.deepEqual(derivedRolePermissions({ ...role, enabled: false }, [parent], permissions, enabledApplications), [])
})

test('全局角色跨应用生效，调离全部部门不会改变权限预览', () => {
  const expected = [1, 2, 3, 5, 6]
  for (const departmentIds of [[1], [2, 3], []]) {
    assert.deepEqual(ids(derivedRolePermissions({ ...role, departmentIds }, [parent], permissions, enabledApplications)), expected)
  }
})

test('菱形继承只计一次，撤掉一条路径后另一路仍可生效', () => {
  const left = { id: 11, enabled: true, permissionIds: [], parentIds: [10] }
  const right = { ...left, id: 12 }
  const child = { ...role, parentIds: [11, 12] }
  for (const parents of [[parent, left, right], [parent, left]]) {
    assert.deepEqual(ids(derivedRolePermissions(child, parents, permissions, enabledApplications)), [1, 2, 3, 5, 6])
  }
  assert.deepEqual(derivedRolePermissions(child, [left, right], permissions, enabledApplications), [])
})

test('全局授权页只按应用选权限，部门页只提供成员入口', async () => {
  const view = name => readFile(new URL('../src/pages/' + name + '.vue', import.meta.url), 'utf8')
  const pages = await Promise.all(['Departments', 'Applications', 'Authorization', 'Constraints', 'Users'].map(view))
  assert.match(pages[0], /部门成员/)
  assert.match(pages[2], /组合分配/)
  assert.match(pages[2], /role-grants\/import/)
  for (const page of pages) assert.doesNotMatch(page, /隔离域|DomainPicker|activeDepartmentId|mongoStorage|\/contexts/)
})
