import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { h, nextTick, ref } from 'vue'
import { findAll, mount, sourceLoader, textContent } from './vue-test-helpers.mjs'

const ORDERS = { id: 1, code: 'orders', name: '预约系统', enabled: true }
const LIBRARY = { id: 2, code: 'library', name: '图书借阅', enabled: true }
const APPLICATIONS = [ORDERS, LIBRARY]
const PERMISSIONS = [
  { id: 1, kind: 'LOGIN', parentId: null, applicationId: 1, enabled: true },
  { id: 2, kind: 'PAGE', parentId: 1, applicationId: 1, enabled: true },
  { id: 3, kind: 'BUTTON', parentId: 2, applicationId: 1, enabled: true },
  { id: 4, kind: 'BUTTON', parentId: 2, applicationId: 1, enabled: true },
  { id: 5, kind: 'LOGIN', parentId: null, applicationId: 2, enabled: true },
  { id: 6, kind: 'BUTTON', parentId: 5, applicationId: 2, enabled: true },
].map(item => ({ ...item, name: '节点' + item.id, code: 'action.' + item.id, sortOrder: item.id }))
const PARENT = { id: 10, permissionIds: [3, 6], parentIds: [], enabled: true, name: '审批查询角色' }
const ROLE = { id: 20, code: 'approver', name: '审批员', description: '', permissionIds: [], parentIds: [10], enabled: true }
const LEFT = { id: 11, enabled: true, permissionIds: [], parentIds: [10] }
const RIGHT = { ...LEFT, id: 12 }
const DIAMOND_CHILD = { ...ROLE, parentIds: [11, 12] }
const BRIDGE = { id: 11, parentIds: [10], permissionIds: [4], enabled: false }
const ENABLED_APPLICATIONS = new Set(APPLICATIONS.map(app => app.id))
const ENABLED_PERMISSIONS = [1, 2, 3, 5, 6]
const DEPARTMENTS = [[1], [2, 3], []]
const BAD_PATHS = [
  [1, { enabled: false }], [2, { enabled: false }], [3, { enabled: false }], [2, { parentId: 3 }],
  [2, { parentId: 5 }], [2, { parentId: 999 }], [2, { parentId: null }],
]
const PAGES = ['Departments', 'Applications', 'Authorization', 'Constraints', 'Users']
const SELECTED = new Set([3, 6])
const CONSOLE_PERMISSIONS = [
  { ...PERMISSIONS[0], code: 'console.login' },
  { ...PERMISSIONS[1], kind: 'MENU', code: 'console.menu.org' },
  { ...PERMISSIONS[2], kind: 'PAGE', code: 'console.org' },
  { ...PERMISSIONS[3], code: 'org.view' },
  { ...PERMISSIONS[3], id: 7, enabled: false, code: 'org.manage' },
]
const EDITOR_ROLE = { ...ROLE, permissionIds: [4, 6] }
const EXPLICIT_DRAFT = { code: ROLE.code, name: ROLE.name, description: '', enabled: true, parentIds: [10], permissionIds: [6, 3] }
const ROLE_CONFLICT = '约束 #8 与 #9 冲突'
const COMPONENTS = [
  'a-alert', 'a-modal', 'a-form', 'a-form-item', 'a-input', 'a-select', 'a-switch', 'a-checkbox', 'a-tree', 'a-button',
]
const ICONS = ['AppstoreOutlined', 'FileSearchOutlined', 'SearchOutlined', 'ArrowRightOutlined']
const PERMISSION_QUERY = ' ACTION.3 '

const load = sourceLoader({
  '../responsive': { isPhone: ref(false) },
  '@ant-design/icons-vue': Object.fromEntries(ICONS.map(name => [name, { render: () => null }])),
})
const { rolePermissionSources, filterPermissionTree, permissionTree } = load('authorization.ts')
const indirectIds = sources => [...sources].filter(([, source]) => !source.direct).map(([id]) => id).sort((a, b) => a - b)

test('R26 预览区分继承、直接授权和自动推导，且保留直接勾选', () => {
  assert.deepEqual(indirectIds(rolePermissionSources(ROLE, [PARENT], PERMISSIONS, ENABLED_APPLICATIONS)), ENABLED_PERMISSIONS)
  const direct = { ...ROLE, permissionIds: [3], parentIds: [] }
  assert.deepEqual(indirectIds(rolePermissionSources(direct, [], PERMISSIONS, ENABLED_APPLICATIONS)), [1, 2])
  assert.deepEqual(direct.permissionIds, [3])
})

test('R26 只有同应用启用的完整登录路径可生效', () => {
  for (const [id, change] of BAD_PATHS) {
    const permissions = PERMISSIONS.map(permission => permission.id === id ? { ...permission, ...change } : permission)
    assert.deepEqual(indirectIds(rolePermissionSources(ROLE, [PARENT], permissions, ENABLED_APPLICATIONS)), [5, 6])
  }
  assert.deepEqual(indirectIds(rolePermissionSources(ROLE, [PARENT], PERMISSIONS, new Set([ORDERS.id]))), [1, 2, 3])
})

test('R26 停用角色不会提供权限，也不会经停用角色继续继承', () => {
  assert.deepEqual(indirectIds(rolePermissionSources({ ...ROLE, parentIds: [BRIDGE.id] }, [PARENT, BRIDGE], PERMISSIONS, ENABLED_APPLICATIONS)), [])
  assert.deepEqual(indirectIds(rolePermissionSources({ ...ROLE, enabled: false }, [PARENT], PERMISSIONS, ENABLED_APPLICATIONS)), [])
})

test('R05/R26 全局角色跨应用生效，调离全部部门时预览结果一致', () => {
  for (const departmentIds of DEPARTMENTS) {
    assert.deepEqual(indirectIds(rolePermissionSources({ ...ROLE, departmentIds }, [PARENT], PERMISSIONS, ENABLED_APPLICATIONS)), ENABLED_PERMISSIONS)
  }
})

test('R26/R34 菱形继承只计一次，保留任一完整路径仍可生效', () => {
  for (const parents of [[PARENT, LEFT, RIGHT], [PARENT, LEFT], [PARENT, RIGHT]]) {
    const result = rolePermissionSources(DIAMOND_CHILD, parents, PERMISSIONS, ENABLED_APPLICATIONS)
    assert.deepEqual(indirectIds(result), ENABLED_PERMISSIONS)
    assert.deepEqual(result.get(3).inheritedFrom, [PARENT.id])
  }
  assert.deepEqual(indirectIds(rolePermissionSources(DIAMOND_CHILD, [LEFT, RIGHT], PERMISSIONS, ENABLED_APPLICATIONS)), [])
})

test('R26 全局授权页提供按应用选权限和组合分配，部门页提供成员入口', async () => {
  const pages = await Promise.all(PAGES.map(name => readFile(new URL('../src/pages/' + name + '.vue', import.meta.url), 'utf8')))
  assert.match(pages[0], /部门成员/)
  assert.match(pages[2], /组合分配/)
  assert.match(pages[2], /role-grants\/import/)
  for (const page of pages) assert.doesNotMatch(page, /隔离域|DomainPicker|activeDepartmentId|mongoStorage|\/contexts/)
})

test('R26 取消直接勾选后继续显示继承来源，自动推导的上级保持独立', () => {
  const alternate = { ...PARENT, id: LEFT.id, permissionIds: [3] }
  const draft = { ...ROLE, parentIds: [PARENT.id, alternate.id], permissionIds: [3, 4] }
  const before = rolePermissionSources(draft, [PARENT, alternate], PERMISSIONS, ENABLED_APPLICATIONS)
  assert.equal(before.size, 6)
  assert.equal(before.get(3).direct, true)
  assert.deepEqual([...before.get(3).inheritedFrom].sort(), [PARENT.id, alternate.id])
  assert.deepEqual(before.get(2), { direct: false, inheritedFrom: [] })
  assert.deepEqual(before.get(4), { direct: true, inheritedFrom: [] })
  const after = rolePermissionSources({ ...draft, permissionIds: [] }, [PARENT, alternate], PERMISSIONS, ENABLED_APPLICATIONS)
  assert.equal(after.get(3).direct, false)
  assert.equal(after.get(3).inheritedFrom.length, 2)
  assert.equal(after.has(4), false)
  assert.equal(after.size, 5)
})

test('R26 搜索名称和编码，叠加仅看已选并保留祖先和原始勾选', () => {
  const tree = permissionTree(PERMISSIONS.slice(0, 4))
  const find = (query, checked) => filterPermissionTree(tree, query, checked)
  assert.deepEqual(find(PERMISSION_QUERY, SELECTED)[0].children[0].children.map(n => n.key), [3])
  assert.deepEqual(find('节点4', SELECTED), [])
  assert.deepEqual(find('节点4', null)[0].children[0].children.map(n => n.key), [4])
  assert.deepEqual(find('', new Set()), [])
  assert.equal(find(' ', null), tree)
  assert.deepEqual(tree[0].children[0].children.map(n => n.key), [3, 4])
  assert.deepEqual([...SELECTED], [3, 6])
})

test('R26 内置控制台权限树保留编码及停用提示，并约束菜单和页面的直接勾选', () => {
  const flatten = tree => tree.flatMap(node => [node, ...flatten(node.children)])
  const builtin = flatten(permissionTree(CONSOLE_PERMISSIONS, true))
  assert.deepEqual(builtin.filter(node => node.disableCheckbox).map(node => node.key), [2, 3, 7])
  assert.deepEqual(builtin.map(node => node.code), CONSOLE_PERMISSIONS.map(node => node.code))
  assert.match(builtin.find(node => node.key === 7).title, /已停用/)
  const external = flatten(permissionTree(CONSOLE_PERMISSIONS))
  assert.ok(external.every(node => !node.disableCheckbox && node.code === undefined))
})

test('R26 角色编辑器跨应用保留勾选，保存时只提交直接授权和直接父角色', async t => {
  const component = load('components/RoleEditor.vue').default
  const saves = []
  const adapters = Object.fromEntries(COMPONENTS.map(name => [name, slots => slots.default?.()]))
  adapters['a-modal'] = slots => [slots.default?.(), slots.footer?.()]
  adapters['a-tree'] = (slots, attrs) => {
    const rows = nodes => nodes.flatMap(node => [h('section', slots.title?.(node)), ...rows(node.children)])
    return rows(attrs['tree-data'])
  }
  const { root, unmount } = mount(component, {
    role: EDITOR_ROLE, roles: [PARENT], applications: APPLICATIONS, permissions: PERMISSIONS,
    saving: false, error: ROLE_CONFLICT, onSave: value => saves.push(JSON.parse(JSON.stringify(value))),
  }, adapters)
  t.after(unmount)
  const find = predicate => {
    const match = findAll(root, predicate)[0]
    assert.ok(match, '找不到交互控件')
    return match
  }
  const tree = () => find(node => node.type === 'a-tree')
  const button = (type, text) => find(node => node.type === type && textContent(node).trim().startsWith(text))
  const check = (id, checked) => tree().props.onCheck({ checked: [id] }, { checked, node: { key: id } })

  assert.equal(find(node => node.type === 'a-alert').props.message, ROLE_CONFLICT)
  assert.deepEqual(tree().props['checked-keys'].checked, [4, 6])
  assert.match(textContent(tree()), /自动推导.*角色继承.*直接授权/s)
  check(4, false)
  check(3, true)
  check(6, false)
  await nextTick()

  button('button', LIBRARY.name).props.onClick()
  await nextTick()
  assert.deepEqual(tree().props['checked-keys'].checked, [6, 3])
  button('a-button', '权限预览').props.onClick()
  await nextTick()
  const preview = find(node => node.props['aria-label'] === '各应用的权限预览')
  assert.match(textContent(preview), /2 个应用中共 5 项生效/)
  assert.match(textContent(preview), /角色继承 · 审批查询角色/)
  assert.match(textContent(preview), /自动推导/)
  button('a-button', '保存').props.onClick()
  assert.deepEqual(saves, [EXPLICIT_DRAFT])
  assert.deepEqual(EDITOR_ROLE.permissionIds, [4, 6])
})
