import { test } from 'node:test'
import assert from 'node:assert/strict'
import { h, nextTick } from 'vue'
import { findAll, mount, textContent } from './vue-fixture.mjs'
import {
  LIBRARY,
  APPLICATIONS,
  PERMISSIONS,
  PARENT,
  ROLE,
  load,
} from './authorization-fixture.mjs'

const EDITOR_ROLE = { ...ROLE, permissionIds: [4, 6] }
const EXPLICIT_DRAFT = { code: ROLE.code, name: ROLE.name, description: '', enabled: true, parentIds: [10], permissionIds: [6, 3] }
const ROLE_CONFLICT = '约束 #8 与 #9 冲突'
const COMPONENTS = [
  'a-alert', 'a-modal', 'a-form', 'a-form-item', 'a-input', 'a-select', 'a-switch', 'a-checkbox', 'a-tree', 'a-button',
]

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
