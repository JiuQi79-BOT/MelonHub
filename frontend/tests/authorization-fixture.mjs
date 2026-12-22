import { ref } from 'vue'
import { sourceLoader } from './vue-fixture.mjs'

const ORDERS = { id: 1, code: 'orders', name: '测试应用一', enabled: true }
const LIBRARY = { id: 2, code: 'library', name: '测试应用二', enabled: true }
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

const ENABLED_APPLICATIONS = new Set(APPLICATIONS.map(app => app.id))
const ENABLED_PERMISSIONS = [1, 2, 3, 5, 6]

const ICONS = ['AppstoreOutlined', 'FileSearchOutlined', 'SearchOutlined', 'ArrowRightOutlined']

const load = sourceLoader({
  '../responsive': { isPhone: ref(false) },
  '@ant-design/icons-vue': Object.fromEntries(ICONS.map(name => [name, { render: () => null }])),
})
const { rolePermissionSources, filterPermissionTree, permissionTree } = load('authorization.ts')
const indirectIds = sources => [...sources].filter(([, source]) => !source.direct).map(([id]) => id).sort((a, b) => a - b)

export {
  PERMISSIONS,
  PARENT,
  ROLE,
  ENABLED_APPLICATIONS,
  ENABLED_PERMISSIONS,
  rolePermissionSources,
  indirectIds,
  ORDERS,
  LEFT,
  filterPermissionTree,
  permissionTree,
  LIBRARY,
  APPLICATIONS,
  load,
}
