import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHashHistory, type RouteRecordRaw } from 'vue-router'
import dayjs from 'dayjs'
import 'dayjs/locale/zh-cn'
import App from './App.vue'
import { useHub } from './store'
import type { AdminFunctionCode } from './types'
import './theme'
import './style.css'

dayjs.locale('zh-cn')

declare module 'vue-router' {
  /** functions: the page needs at least one of them; without it the console returns to the overview. */
  interface RouteMeta { title: string; group?: string; domain?: boolean; functions?: AdminFunctionCode[]; allDepartments?: boolean }
}

const routes: RouteRecordRaw[] = [
  { path: '/', component: () => import('./pages/Overview.vue'), meta: { title: '概览', domain: true } },
  { path: '/departments', component: () => import('./pages/Departments.vue'), meta: { title: '部门', group: '组织与软件', functions: ['org.view'] } },
  { path: '/users', component: () => import('./pages/Users.vue'), meta: { title: '用户', group: '组织与软件', functions: ['org.view'] } },
  { path: '/applications', component: () => import('./pages/Applications.vue'), meta: { title: '软件接入', group: '组织与软件', functions: ['org.view'] } },
  { path: '/authorization', component: () => import('./pages/Authorization.vue'), meta: { title: '统一授权', group: '授权治理', functions: ['domain.view'], allDepartments: true } },
  { path: '/constraints', component: () => import('./pages/Constraints.vue'), meta: { title: '授权约束', group: '授权治理', functions: ['domain.view'], allDepartments: true } },
  { path: '/roles', component: () => import('./pages/Roles.vue'), meta: { title: '角色', group: '授权管理', domain: true, functions: ['domain.view'] } },
  { path: '/permissions', component: () => import('./pages/Permissions.vue'), meta: { title: '权限', group: '授权管理', domain: true, functions: ['domain.view'] } },
  { path: '/assignments', component: () => import('./pages/Assignments.vue'), meta: { title: '用户授权', group: '授权管理', domain: true, functions: ['domain.view'] } },
  { path: '/approvals', component: () => import('./pages/Approvals.vue'), meta: { title: '审批中心', group: '授权治理', functions: ['governance.view'] } },
  { path: '/reviews', component: () => import('./pages/Reviews.vue'), meta: { title: '权限复核', group: '授权治理', functions: ['governance.view'] } },
  { path: '/simulate', component: () => import('./pages/Simulate.vue'), meta: { title: '权限诊断', group: '授权治理', functions: ['domain.view'] } },
  { path: '/audit', component: () => import('./pages/Audit.vue'), meta: { title: '审计日志', group: '安全与审计', functions: ['audit.view'] } },
  { path: '/status', component: () => import('./pages/Status.vue'), meta: { title: '系统状态', group: '安全与审计', functions: ['system.view'] } },
  { path: '/accounts', redirect: '/authorization' },
  { path: '/admin-roles', redirect: '/authorization' },
  { path: '/integration', component: () => import('./pages/Integration.vue'), meta: { title: '接入指南', group: '开发接入' } },
  { path: '/:pathMatch(.*)*', redirect: '/' },
]

const router = createRouter({ history: createWebHashHistory(), routes })
const pinia = createPinia()
const unifiedTabs: Record<string, string> = {
  '/roles': 'roles', '/permissions': 'permissions', '/assignments': 'grants',
  '/approvals': 'governance', '/reviews': 'governance', '/simulate': 'grants',
}
router.beforeEach(to => {
  const hub = useHub(pinia)
  const tab = unifiedTabs[to.path]
  if (hub.mongoStorage && tab) return { path: '/authorization', query: { tab } }
  if (to.meta.allDepartments && hub.me && !hub.me.allDepartments) return '/'
  if (to.meta.functions && hub.me && !to.meta.functions.some(fn => hub.can(fn))) return '/'
})
router.afterEach(to => { document.title = `${to.meta.title} · MelonHub 统一权限平台` })

createApp(App).use(pinia).use(router).mount('#app')
