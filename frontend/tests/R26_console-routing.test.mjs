import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createMemoryHistory, createRouter } from 'vue-router'
import { sourceLoader } from './vue-fixture.mjs'
import { FULL, APP_OPERATOR, ORG_OPERATOR, AUDITOR } from './console-routing-fixture.mjs'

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
