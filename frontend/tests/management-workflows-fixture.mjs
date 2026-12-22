import assert from 'node:assert/strict'
import { createPinia } from 'pinia'
import { h, nextTick, ref } from 'vue'
import { findAll, mount, sourceLoader, textContent } from './vue-fixture.mjs'

const AUTHORIZATION = '/admin/authorization'
const CONSTRAINTS = AUTHORIZATION + '/constraints'

const USER_ID = 17
const GRANTS = AUTHORIZATION + '/users/' + USER_ID + '/roles'

const ADMIN = {
  role: 'SUPER_ADMIN', allDepartments: true, allApplications: true, departmentIds: [], applicationIds: [],
  functions: ['org.view', 'authorization.view', 'authorization.assign', 'authorization.configure', 'authorization.import', 'audit.view', 'user.status'],
}

const RULE = { id: 3, scope: 'USER_ROLE', type: 'CARDINALITY', enabled: true, params: { minimum: 0, maximum: 2 } }

const HTTP_FAILURE = '请求失败（HTTP 403）'
const CONFLICT_FAILURE = '约束 #3、#8 不满足'
const GRANT_TARGET = { id: USER_ID, name: '用户甲', externalId: 'staff-a', departmentIds: [2, 3], enabled: true }

const ROLE_LIST = [
  { id: 10, code: 'role.first', name: '最初角色', enabled: true, parentIds: [], permissionIds: [] },
  { id: 11, code: 'role.second', name: '配套角色', enabled: true, parentIds: [], permissionIds: [] },
  { id: 12, code: 'role.expired', name: '曾分配角色', enabled: true, parentIds: [], permissionIds: [] },
  { id: 13, code: 'role.disabled', name: '停用角色', enabled: false, parentIds: [], permissionIds: [] },
]
const ASSIGNMENTS = [
  { roleId: 10, grantId: 'effective', grantedBy: 'admin', expiresAt: '2099-01-01T00:00:00Z' },
  { roleId: 12, grantId: 'expired', grantedBy: 'admin', expiresAt: '2000-01-01T00:00:00Z' },
]

const EMPTY_RESULT = { items: [], total: 0, page: 1, size: 20 }
const ICONS = [
  'DownloadOutlined', 'ReloadOutlined', 'SafetyCertificateOutlined', 'FileSearchOutlined', 'PlusOutlined',
  'DownOutlined', 'ExportOutlined', 'ImportOutlined', 'SearchOutlined', 'ArrowRightOutlined', 'AppstoreOutlined',
]
const ANT_COMPONENTS = [
  'a-alert', 'a-badge', 'a-button', 'a-card', 'a-col', 'a-date-picker', 'a-descriptions', 'a-descriptions-item',
  'a-dropdown', 'a-form', 'a-form-item', 'a-input', 'a-input-number', 'a-input-search', 'a-menu', 'a-menu-item',
  'a-menu-divider', 'a-modal', 'a-pagination', 'a-popconfirm', 'a-radio-group', 'a-range-picker', 'a-row', 'a-select',
  'a-space', 'a-switch', 'a-tab-pane', 'a-table', 'a-table-column', 'a-tabs', 'a-tag', 'a-textarea', 'a-tooltip', 'a-tree',
  'a-checkbox', 'a-drawer', 'a-auto-complete', 'a-divider', 'a-input-password', 'a-list', 'a-list-item', 'a-spin', 'a-statistic',
]

const defaultSlot = slots => slots.default?.()
const adapters = Object.fromEntries(ANT_COMPONENTS.map(name => [name, defaultSlot]))
adapters['a-modal'] = (slots, attrs) => attrs.open ? slots.default?.() : undefined
adapters['a-dropdown'] = slots => [slots.default?.(), slots.overlay?.()]
adapters['a-table'] = (slots, attrs) => [
  slots.default?.(),
  ...(attrs['data-source'] ?? []).map(record => h('tr',
    (attrs.columns ?? []).filter(column => column.key === 'actions')
      .flatMap(column => slots.bodyCell?.({ column, record }) ?? []))),
]

function setup(t, page, { get, send, principal = ADMIN, query = {} }) {
  const messages = []
  const calls = []
  const api = {
    get: async (path, params) => {
      calls.push(['GET', path, params])
      return get(path, params)
    },
    send: async (method, path, payload) => {
      calls.push([method, path, JSON.parse(JSON.stringify(payload ?? null))])
      return send?.(method, path, payload)
    },
    errorText: error => error.message,
  }
  const load = sourceLoader({
    '../api': api,
    './api': api,
    '../responsive': { isPhone: ref(false) },
    '@ant-design/icons-vue': Object.fromEntries(ICONS.map(name => [name, { render: () => null }])),
    'ant-design-vue': {
      message: Object.fromEntries(['warning', 'error', 'success'].map(level => [level, text => messages.push([level, text])])),
      Grid: { useBreakpoint: () => ref({ lg: true }) },
      Modal: { success: input => messages.push(['success', input.title]) },
    },
    'vue-router': { useRoute: () => ({ query }), useRouter: () => ({ push() {} }) },
  })
  const pinia = createPinia()
  load('store.ts').useHub(pinia).signIn(principal)
  const view = mount(load('pages/' + page + '.vue').default, {}, adapters, app => app.use(pinia))
  t.after(view.unmount)
  const all = (type, filter = () => true, scope = view.root) =>
    findAll(scope, node => node.type === type && filter(node))
  const one = (type, filter, scope) => {
    const match = all(type, filter, scope)[0]
    assert.ok(match, '找不到 ' + type)
    return match
  }
  const label = (type, text) => one(type, p => textContent(p).trim() === text)
  const modal = title => one('a-modal', node => node.props.open && node.props.title === title)
  const update = (node, value) => node.props['onUpdate:value'](value)
  return { calls, messages, all, one, label, modal, update }
}

async function settle() {
  await new Promise(resolve => setImmediate(resolve))
  await nextTick()
}

export {
  CONSTRAINTS,
  RULE,
  setup,
  settle,
  USER_ID,
  ADMIN,
  HTTP_FAILURE,
  GRANT_TARGET,
  EMPTY_RESULT,
  AUTHORIZATION,
  GRANTS,
  CONFLICT_FAILURE,
  ROLE_LIST,
  ASSIGNMENTS,
}
