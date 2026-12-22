import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createMemoryHistory, createRouter } from 'vue-router'
import { createPinia } from 'pinia'
import { sourceLoader } from './vue-test-helpers.mjs'

const FULL = {
  role: 'SUPER_ADMIN',
  allDepartments: true,
  allApplications: true,
  departmentIds: [],
  applicationIds: [],
  functions: ['authorization.view', 'governance.view', 'org.view', 'audit.view', 'system.view', 'role.manage', 'user.status', 'user.credentials'],
}
const APP_OPERATOR = {
  role: 'APP_ADMIN', allDepartments: true, allApplications: false, departmentIds: [], applicationIds: [7],
  functions: ['authorization.view', 'org.view', 'user.status', 'user.credentials'],
}
const ORG_OPERATOR = {
  role: 'DEPARTMENT_ADMIN', allDepartments: false, allApplications: true, departmentIds: [2], applicationIds: [],
  functions: ['authorization.view', 'org.view', 'role.manage', 'user.status'],
}
const AUDITOR = { ...FULL, role: 'AUDITOR', functions: ['audit.view'] }
const GOVERNANCE_READER = { ...FULL, role: 'ADMIN', functions: ['governance.view'] }
const ROUTES = [
  [FULL, '/authorization', '/authorization', '全局授权'],
  [FULL, '/constraints', '/constraints', '授权约束'],
  [FULL, '/users', '/users', '用户'],
  [APP_OPERATOR, '/authorization', '/authorization', '全局授权'],
  [APP_OPERATOR, '/applications', '/applications', '软件接入'],
  [APP_OPERATOR, '/users', '/', '概览'],
  [APP_OPERATOR, '/departments', '/', '概览'],
  [APP_OPERATOR, '/constraints', '/', '概览'],
  [ORG_OPERATOR, '/authorization', '/', '概览'],
  [ORG_OPERATOR, '/constraints', '/', '概览'],
  [GOVERNANCE_READER, '/authorization', '/authorization', '全局授权'],
  [GOVERNANCE_READER, '/constraints', '/', '概览'],
  [AUDITOR, '/audit', '/audit', '审计日志'],
  [AUDITOR, '/status', '/', '概览'],
  [AUDITOR, '/integration', '/integration', '接入指南'],
  [FULL, '/accounts', '/authorization', '全局授权'],
  [FULL, '/admin-roles', '/authorization', '全局授权'],
  [AUDITOR, '/admin-roles', '/', '概览'],
  [FULL, '/removed-route', '/', '概览'],
]
const PAGE_MODULES = ['Overview', 'Departments', 'Users', 'Applications', 'Authorization', 'Constraints', 'Audit', 'Status', 'Integration']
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
const GRANT_TARGET = {
  id: 17, name: '示例用户', externalId: 'example-user', enabled: false, telephone: '仅用于断言不传递的测试字段',
}
const GRANT_SUMMARY = { id: GRANT_TARGET.id, name: GRANT_TARGET.name, externalId: GRANT_TARGET.externalId, enabled: GRANT_TARGET.enabled }
const WRONG_TARGET_ID = 18

test('R26 使用实际路由规则鉴权，覆盖受限范围、可选功能和旧地址', async t => {
  let router
  let pinia
  const app = {
    use(plugin) { if (plugin.install && !plugin.push) pinia = plugin; return this },
    mount() {},
  }
  globalThis.document = { title: '' }
  t.after(() => { delete globalThis.document })
  const load = sourceLoader({
    vue: { ...(await import('vue')), createApp: () => app },
    'vue-router': {
      createWebHashHistory: createMemoryHistory,
      createRouter: options => { router = createRouter(options); return router },
    },
    './App.vue': {},
    './style.css': {},
    './theme': {},
    ...Object.fromEntries(PAGE_MODULES.map(page => ['./pages/' + page + '.vue', { render: () => null }])),
  })
  load('main.ts')
  const hub = load('store.ts').useHub(pinia)
  for (const [principal, requested, path, title] of ROUTES) {
    await router.push('/')
    hub.signIn(principal)
    await router.push(requested)
    assert.equal(router.currentRoute.value.path, path, principal.role + ' ' + requested)
    assert.equal(document.title, title + ' · MelonHub 统一权限平台')
  }
})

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

test('R26 跨页分配只传递所选用户的显示字段，并在读取或会话变化后清空', () => {
  const cleared = []
  const hub = sourceLoader({ './api': { session: { clear: () => cleared.push(true) } } })('store.ts').useHub(createPinia())
  hub.signIn(FULL)
  hub.prepareGrant(GRANT_TARGET)
  assert.deepEqual(hub.takeGrantTarget(GRANT_TARGET.id), GRANT_SUMMARY)
  assert.equal(hub.takeGrantTarget(GRANT_TARGET.id), undefined)
  hub.prepareGrant(GRANT_TARGET)
  assert.equal(hub.takeGrantTarget(WRONG_TARGET_ID), undefined)
  assert.equal(hub.takeGrantTarget(GRANT_TARGET.id), undefined)
  hub.prepareGrant(GRANT_TARGET)
  hub.signIn(ORG_OPERATOR)
  assert.equal(hub.takeGrantTarget(GRANT_TARGET.id), undefined)
  hub.prepareGrant(GRANT_TARGET)
  hub.signOut()
  assert.equal(hub.takeGrantTarget(GRANT_TARGET.id), undefined)
  assert.equal(hub.me, null)
  assert.equal(cleared.length, 1)
})
