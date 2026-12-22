import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createPinia } from 'pinia'
import { h, nextTick, ref } from 'vue'
import { findAll, mount, sourceLoader, textContent } from './vue-test-helpers.mjs'

const AUTHORIZATION = '/admin/authorization'
const CONSTRAINTS = AUTHORIZATION + '/constraints'
const AUDIT = '/admin/audit'
const RUNTIME = AUDIT + '/runtime'
const USER_ID = 17
const GRANTS = AUTHORIZATION + '/users/' + USER_ID + '/roles'
const IMPORT = AUTHORIZATION + '/role-grants/import'
const ROLES = AUTHORIZATION + '/roles'
const CONTACT = '/admin/users/' + USER_ID + '/contact'
const ADMIN = {
  role: 'SUPER_ADMIN', allDepartments: true, allApplications: true, departmentIds: [], applicationIds: [],
  functions: ['org.view', 'authorization.view', 'authorization.assign', 'authorization.configure', 'authorization.import', 'audit.view', 'user.status'],
}
const ORG_MANAGER = { ...ADMIN, role: 'DEPARTMENT_ADMIN', allDepartments: false, departmentIds: [2] }
const RULE = { id: 3, scope: 'USER_ROLE', type: 'CARDINALITY', enabled: true, params: { minimum: 0, maximum: 2 } }
const RULE_PATH = CONSTRAINTS + '/' + RULE.id
const RULE_ENABLED_PATH = RULE_PATH + '/enabled'
const RULE_UPDATED = { scope: RULE.scope, type: RULE.type, enabled: true, params: { minimum: 1, maximum: 2 } }
const RULE_CREATED = { scope: RULE.scope, type: RULE.type, enabled: true, params: { minimum: 0 } }
const CONFLICTS = [{ constraintId: 3, message: '角色数量不符合规则' }, { constraintId: 8, message: '角色互斥' }]
const STATUS_TARGETS = [['userId', 1], ['roleId', 2], ['applicationId', 3]]
const INVALID_ID = 0
const INVALID_MINIMUM = -1
const RUNTIME_BASE_QUERY = { requestId: undefined, actorId: undefined, from: undefined, to: undefined, page: 1, size: 100 }
const RUNTIME_INTERVAL = ['2026-01-31', '2026-02-01']
const RUNTIME_TRACE = 'x'.repeat(128)
const RUNTIME_QUERY = {
  ...RUNTIME_BASE_QUERY, requestId: RUNTIME_TRACE, actorId: 1,
  from: '2026-01-31T00:00:00+08:00', to: '2026-02-01T23:59:59.999+08:00',
}
const RUNTIME_ROW = { timestamp: '2026-02-01T00:00:00+08:00', layer: 'controller', className: 'AuditController', methodName: 'load', durationMs: 2 }
const HTTP_FAILURE = '请求失败（HTTP 403）'
const CONFLICT_FAILURE = '约束 #3、#8 不满足'
const GRANT_TARGET = { id: USER_ID, name: '用户甲', externalId: 'staff-a', departmentIds: [2, 3], enabled: true }
const CONTACT_RESULT = { name: '用户甲', telephone: '' }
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
const COMPANIONS = [10, 11]
const IMPORT_ROW = { externalId: GRANT_TARGET.externalId, roleCode: ROLE_LIST[0].code, expiresAt: ASSIGNMENTS[0].expiresAt }
const IMPORT_VALID = [[IMPORT_ROW], Array.from({ length: 500 }, (_, i) => ({ ...IMPORT_ROW, externalId: 'staff-' + i }))]
const IMPORT_INVALID = [
  '{', JSON.stringify({ grants: [IMPORT_ROW] }), JSON.stringify([]),
  JSON.stringify([null]), JSON.stringify([{ ...IMPORT_ROW, externalId: ' ' }]),
  JSON.stringify([{ ...IMPORT_ROW, roleCode: '' }]), JSON.stringify([{ ...IMPORT_ROW, departmentId: 2 }]),
  JSON.stringify([...IMPORT_VALID[1], IMPORT_ROW]),
]
const STATUS_PATH = '/admin/system/status'
const HEALTH_BASE = { version: 'fixture', uptimeSeconds: 60, javaVersion: '17', databaseLatencyMs: 1, database: 'UP' }
const HEALTH_STATES = [
  [{ ...HEALTH_BASE, cache: 'UP', rateLimit: 'GLOBAL' }, '正常', 'success'],
  [{ ...HEALTH_BASE, cache: 'DOWN', rateLimit: 'GLOBAL_DEGRADED' }, '不可用（已回退数据库校验）', 'warning'],
  [{ ...HEALTH_BASE, cache: 'RECOVERING', rateLimit: 'GLOBAL_DEGRADED' }, '恢复中（暂用数据库校验）', 'processing'],
  [{ ...HEALTH_BASE, cache: 'DISABLED', rateLimit: 'LOCAL' }, '未启用', 'default'],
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

test('R35 授权约束页创建、修改、停用及删除规则，非法范围保留原表单', async t => {
  const page = setup(t, 'Constraints', { get: () => [RULE] })
  await settle()
  page.label('a-button', '新建约束').props.onClick()
  await settle()
  const modalTitle = '新建约束'
  const inputs = () => page.all('a-input-number', undefined, page.modal(modalTitle))
  page.update(inputs()[0], INVALID_MINIMUM)
  await settle()
  await page.modal(modalTitle).props.onOk()
  assert.deepEqual(page.calls, [['GET', CONSTRAINTS, undefined]])
  assert.match(page.messages.at(-1)[1], /数量须为非负整数/)
  assert.ok(page.modal(modalTitle))

  page.update(inputs()[0], RULE_CREATED.params.minimum)
  await settle()
  await page.modal(modalTitle).props.onOk()
  assert.deepEqual(page.calls.slice(-2), [['POST', CONSTRAINTS, RULE_CREATED], ['GET', CONSTRAINTS, undefined]])

  page.label('a-button', '编辑').props.onClick()
  await settle()
  const editing = page.modal('编辑约束')
  page.update(page.all('a-input-number', undefined, editing)[0], RULE_UPDATED.params.minimum)
  await settle()
  await editing.props.onOk()
  assert.deepEqual(page.calls.slice(-2), [['PUT', RULE_PATH, RULE_UPDATED], ['GET', CONSTRAINTS, undefined]])

  await page.label('a-button', '停用').props.onClick()
  assert.deepEqual(page.calls.slice(-2), [['PUT', RULE_ENABLED_PATH, { enabled: false }], ['GET', CONSTRAINTS, undefined]])
  await page.one('a-popconfirm').props.onConfirm()
  assert.deepEqual(page.calls.slice(-2), [['DELETE', RULE_PATH, null], ['GET', CONSTRAINTS, undefined]])
})

test('R35 授权约束页分别查询用户、角色及应用并展示多条违规编号', async t => {
  const page = setup(t, 'Constraints', {
    get: (url, params) => url === CONSTRAINTS ? [RULE] : {
      rules: [RULE], violations: params.userId ? CONFLICTS : [],
    },
  })
  await settle()
  const inspect = () => page.label('a-button', '查看适用规则').props.onClick()
  const target = page.one('a-select', node => node.props.options?.some(option => option.value === 'userId'))
  const id = page.one('a-input-number', node => node.props.placeholder === '对象 ID')
  page.update(id, INVALID_ID)
  await inspect()
  assert.deepEqual(page.calls, [['GET', CONSTRAINTS, undefined]])
  assert.deepEqual(page.messages.at(-1), ['warning', '请输入正整数 ID'])
  for (const [type, value] of STATUS_TARGETS) {
    page.update(target, type)
    page.update(id, value)
    await inspect()
    await settle()
    assert.deepEqual(page.calls.at(-1), ['GET', CONSTRAINTS + '/status', { [type]: value }])
    const alert = page.one('a-alert')
    if (type === 'userId') {
      assert.equal(alert.props.type, 'warning')
      assert.match(alert.props.message, /#3.*#8/)
    } else {
      assert.equal(alert.props.type, 'success')
    }
  }
})

test('R36 用户联系方式以当前数字 ID 请求，按完整部门范围限制并展示请求错误', async t => {
  const list = { ...EMPTY_RESULT, items: [GRANT_TARGET], total: 1 }
  const manager = setup(t, 'Users', { get: () => list, principal: ORG_MANAGER })
  await settle()
  assert.deepEqual(manager.calls.map(call => call[1]), ['/admin/users'])
  const deniedMenu = manager.label('a-menu-item', '查看联系方式')
  assert.equal(deniedMenu.props.disabled, true)
  manager.one('a-menu').props.onClick({ key: 'contact' })
  await settle()
  assert.deepEqual(manager.calls.map(call => call[1]), ['/admin/users'])

  let failed = false
  const page = setup(t, 'Users', { get: path => {
    if (path !== CONTACT) return list
    if (failed) throw new Error(HTTP_FAILURE)
    return CONTACT_RESULT
  } })
  await settle()
  assert.equal(page.label('a-menu-item', '查看联系方式').props.disabled, false)
  const requestContact = () => page.one('a-menu').props.onClick({ key: 'contact' })
  requestContact()
  await settle()
  assert.deepEqual(page.calls.at(-1), ['GET', CONTACT, undefined])
  const details = page.modal('用户联系方式')
  assert.match(textContent(details), /用户甲.*未登记/s)
  details.props.onCancel()
  await settle()
  failed = true
  requestContact()
  await settle()
  assert.deepEqual(page.messages.at(-1), ['error', HTTP_FAILURE])
  assert.equal(page.all('a-modal', node => node.props.open && node.props.title === '用户联系方式').length, 0)
})

test('R37 运行日志提交上海时区的日期边界，显示可用、离线及错误状态', async t => {
  let result = { available: true, items: [RUNTIME_ROW] }
  const page = setup(t, 'Audit', { get: path => {
    if (path !== RUNTIME) return EMPTY_RESULT
    if (result instanceof Error) throw result
    return result
  } })
  await settle()
  page.label('a-button', '运行日志').props.onClick()
  await settle()
  const dialog = 'MongoDB 运行日志'
  const input = (type, props) => page.one(type, props, page.modal(dialog))
  const submit = () => input('a-form').props.onSubmit({ preventDefault() {} })
  assert.deepEqual(page.calls.at(-1), ['GET', RUNTIME, RUNTIME_BASE_QUERY])
  assert.deepEqual(input('a-table').props['data-source'], [RUNTIME_ROW])

  page.update(input('a-input', node => node.props.placeholder === 'X-Request-Id'), RUNTIME_TRACE + 'a')
  await submit()
  assert.deepEqual(page.calls.at(-1), ['GET', RUNTIME, RUNTIME_BASE_QUERY])
  assert.match(page.messages.at(-1)[1], /请求编号格式不正确/)

  page.update(input('a-input', node => node.props.placeholder === 'X-Request-Id'), ' ' + RUNTIME_TRACE + ' ')
  page.update(input('a-input-number'), RUNTIME_QUERY.actorId)
  page.update(input('a-range-picker'), RUNTIME_INTERVAL)
  result = { available: false, items: [] }
  await submit()
  await settle()
  assert.deepEqual(page.calls.at(-1), ['GET', RUNTIME, RUNTIME_QUERY])
  assert.match(textContent(page.modal(dialog)), /独立日志库未启用或暂时不可用/)
  assert.equal(page.all('a-table', undefined, page.modal(dialog)).length, 0)

  result = new Error(HTTP_FAILURE)
  await submit()
  assert.deepEqual(page.messages.at(-1), ['error', HTTP_FAILURE])
})

test('R26 组合分配使用已有有效角色作为初值，按整组提交并保留冲突表单', async t => {
  let fail = true
  const page = setup(t, 'Authorization', {
    query: { tab: 'grants', userId: String(USER_ID) },
    get: path => path === ROLES ? ROLE_LIST : path === GRANTS ? ASSIGNMENTS : [],
    send: () => { if (fail) throw new Error(CONFLICT_FAILURE) },
  })
  await settle()
  page.label('a-button', '组合分配').props.onClick()
  await settle()
  const dialog = '组合分配全局角色'
  const select = () => page.one('a-select', undefined, page.modal(dialog))
  assert.deepEqual(select().props.value, [10])
  assert.deepEqual(select().props.options.map(option => option.value), [10, 11, 12])
  page.update(select(), COMPANIONS)
  await page.modal(dialog).props.onOk()
  await settle()
  assert.deepEqual(page.calls.at(-1), ['PUT', GRANTS, { roleIds: COMPANIONS }])
  assert.deepEqual(select().props.value, COMPANIONS)
  assert.equal(page.one('a-alert', undefined, page.modal(dialog)).props.message, CONFLICT_FAILURE)

  fail = false
  page.update(select(), [])
  await page.modal(dialog).props.onOk()
  await settle()
  assert.deepEqual(page.calls.slice(-2), [['PUT', GRANTS, { roleIds: [] }], ['GET', GRANTS, undefined]])
  assert.equal(page.all('a-modal', node => node.props.open && node.props.title === dialog).length, 0)
})

test('R26 批量分配提交 1 至 500 条，输入无效或服务拒绝时保留导入数据', async t => {
  let fail = false
  const page = setup(t, 'Authorization', {
    query: { tab: 'grants', userId: String(USER_ID) },
    get: () => [],
    send: () => {
      if (fail) throw new Error(CONFLICT_FAILURE)
      return { created: 1, updated: 0, unchanged: 0 }
    },
  })
  await settle()
  const dialog = '按外部标识批量导入全局角色'
  const open = async () => { page.label('a-button', '批量导入').props.onClick(); await settle() }
  const textarea = () => page.one('a-textarea', undefined, page.modal(dialog))
  await open()
  const before = page.calls.length
  for (const input of IMPORT_INVALID) {
    page.update(textarea(), input)
    await page.modal(dialog).props.onOk()
    await settle()
    assert.ok(page.one('a-alert', undefined, page.modal(dialog)).props.message)
  }
  assert.equal(page.calls.length, before)
  fail = true
  const oneRow = JSON.stringify(IMPORT_VALID[0])
  page.update(textarea(), oneRow)
  await page.modal(dialog).props.onOk()
  await settle()
  assert.deepEqual(page.calls.at(-1), ['POST', IMPORT, { grants: IMPORT_VALID[0] }])
  assert.equal(textarea().props.value, oneRow)
  assert.equal(page.one('a-alert', undefined, page.modal(dialog)).props.message, CONFLICT_FAILURE)
  fail = false
  for (const rows of IMPORT_VALID) {
    page.update(textarea(), JSON.stringify(rows))
    await page.modal(dialog).props.onOk()
    await settle()
    assert.deepEqual(page.calls.slice(-2), [['POST', IMPORT, { grants: rows }], ['GET', GRANTS, undefined]])
    await open()
    assert.equal(textarea().props.value, '')
  }
})

test('R38 状态页区分缓存正常、降级回库、恢复中与禁用，并显示读取错误', async t => {
  let result = HEALTH_STATES[0][0]
  const page = setup(t, 'Status', { get: () => {
    if (result instanceof Error) throw result
    return result
  } })
  await settle()
  const refresh = () => page.label('a-button', '刷新').props.onClick()
  for (const [data, label, status] of HEALTH_STATES) {
    result = data
    await refresh()
    await settle()
    assert.deepEqual(page.calls.at(-1), ['GET', STATUS_PATH, undefined])
    assert.equal(page.one('a-badge', node => node.props.text === label).props.status, status)
    if (data.rateLimit === 'GLOBAL_DEGRADED') {
      assert.equal(page.one('a-badge', node => node.props.text === '全局配置，Redis 降级').props.status, 'warning')
    }
  }
  result = { ...HEALTH_STATES[1][0], database: 'DOWN' }
  await refresh()
  await settle()
  assert.equal(page.one('a-alert', node => node.props.message === '数据库不可用').props.type, 'error')
  result = new Error(HTTP_FAILURE)
  await refresh()
  await settle()
  assert.equal(page.one('a-alert', node => node.props.message === HTTP_FAILURE).props.type, 'error')
})
