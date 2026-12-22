import { test } from 'node:test'
import assert from 'node:assert/strict'
import { PERMISSIONS, filterPermissionTree, permissionTree } from './authorization-fixture.mjs'

const SELECTED = new Set([3, 6])

const PERMISSION_QUERY = ' ACTION.3 '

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
