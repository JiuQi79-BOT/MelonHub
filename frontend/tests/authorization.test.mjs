import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import ts from 'typescript'

const source = await readFile(new URL('../src/authorization.ts', import.meta.url), 'utf8')
const { outputText } = ts.transpileModule(source, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext } })
const { rolePermissionSources, filterPermissionTree, permissionTree } = await import(`data:text/javascript;base64,${Buffer.from(outputText).toString('base64')}`)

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
const indirectIds = sources => [...sources].filter(([, source]) => !source.direct).map(([id]) => id).sort()

test('V05: previews inherited permissions and ancestors while keeping explicit choices independent', () => {
  assert.deepEqual(indirectIds(rolePermissionSources(role, [parent], permissions, enabledApplications)), [1, 2, 3, 5, 6])
  const direct = { ...role, permissionIds: [3], parentIds: [] }
  assert.deepEqual(indirectIds(rolePermissionSources(direct, [], permissions, enabledApplications)), [1, 2])
  assert.deepEqual(direct.permissionIds, [3])
})

test('V06/V17: excludes a permission unless an enabled same-application path reaches login', () => {
  const preview = (id, change) => indirectIds(rolePermissionSources(role, [parent],
    permissions.map(permission => permission.id === id ? { ...permission, ...change } : permission), enabledApplications))
  for (const id of [1, 2, 3]) assert.deepEqual(preview(id, { enabled: false }), [5, 6])
  assert.deepEqual(preview(2, { parentId: 3 }), [5, 6])
  assert.deepEqual(preview(2, { parentId: 5 }), [5, 6])
  assert.deepEqual(indirectIds(rolePermissionSources(role, [parent], permissions, new Set([1]))), [1, 2, 3])
})

test('V17: disabled roles contribute no permissions and stop inheritance through their parents', () => {
  const bridge = { id: 11, parentIds: [10], permissionIds: [4], enabled: false }
  assert.deepEqual(indirectIds(rolePermissionSources({ ...role, parentIds: [11] }, [parent, bridge], permissions, enabledApplications)), [])
  assert.deepEqual(indirectIds(rolePermissionSources({ ...role, enabled: false }, [parent], permissions, enabledApplications)), [])
})

test('全局角色跨应用生效，调离全部部门不会改变权限预览', () => {
  const expected = [1, 2, 3, 5, 6]
  for (const departmentIds of [[1], [2, 3], []]) {
    assert.deepEqual(indirectIds(rolePermissionSources({ ...role, departmentIds }, [parent], permissions, enabledApplications)), expected)
  }
})

test('菱形继承只计一次，撤掉一条路径后另一路仍可生效', () => {
  const left = { id: 11, enabled: true, permissionIds: [], parentIds: [10] }
  const right = { ...left, id: 12 }
  const child = { ...role, parentIds: [11, 12] }
  for (const parents of [[parent, left, right], [parent, left]]) {
    assert.deepEqual(indirectIds(rolePermissionSources(child, parents, permissions, enabledApplications)), [1, 2, 3, 5, 6])
  }
  assert.deepEqual(indirectIds(rolePermissionSources(child, [left, right], permissions, enabledApplications)), [])
})

test('全局授权页只按应用选权限，部门页只提供成员入口', async () => {
  const view = name => readFile(new URL('../src/pages/' + name + '.vue', import.meta.url), 'utf8')
  const pages = await Promise.all(['Departments', 'Applications', 'Authorization', 'Constraints', 'Users'].map(view))
  assert.match(pages[0], /部门成员/)
  assert.match(pages[2], /组合分配/)
  assert.match(pages[2], /role-grants\/import/)
  for (const page of pages) assert.doesNotMatch(page, /隔离域|DomainPicker|activeDepartmentId|mongoStorage|\/contexts/)
})

test('直接勾选、已有继承和自动推导互不覆盖，撤销直接授权后继承仍有效', () => {
  const second = { ...parent, id: 11, permissionIds: [3] }
  const draft = { ...role, parentIds: [10, 11], permissionIds: [3, 4] }
  const before = rolePermissionSources(draft, [parent, second], permissions, enabledApplications)
  assert.equal(before.size, 6)
  assert.equal(before.get(3).direct, true)
  assert.deepEqual([...before.get(3).inheritedFrom].sort(), [10, 11])
  assert.deepEqual(before.get(2), { direct: false, inheritedFrom: [] })
  assert.deepEqual(before.get(4), { direct: true, inheritedFrom: [] })
  const after = rolePermissionSources({ ...draft, permissionIds: [] }, [parent, second], permissions, enabledApplications)
  assert.equal(after.get(3).direct, false)
  assert.equal(after.get(3).inheritedFrom.length, 2)
  assert.equal(after.has(4), false)
  assert.equal(after.size, 5)
})

test('搜索名称与编码、仅看已选可叠加，保留层级并且不改动原树', () => {
  const items = permissions.slice(0, 4).map(p => ({ ...p, name: '节点' + p.id, code: 'action.' + p.id, sortOrder: p.id }))
  const tree = permissionTree(items)
  const find = (query, checked) => filterPermissionTree(tree, query, checked)
  const selected = new Set([3, 6])
  assert.deepEqual(find(' ACTION.3 ', selected)[0].children[0].children.map(n => n.key), [3])
  assert.deepEqual(find('节点4', selected), [])
  assert.deepEqual(find('节点4', null)[0].children[0].children.map(n => n.key), [4])
  assert.deepEqual(find('', new Set()), [])
  assert.deepEqual(tree[0].children[0].children.map(n => n.key), [3, 4])
  assert.deepEqual([...selected], [3, 6])
})
