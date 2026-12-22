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
  interface RouteMeta { title: string; group?: string; functions?: AdminFunctionCode[]; allDepartments?: boolean; allApplications?: boolean }
}

const routes: RouteRecordRaw[] = [
  { path: '/', component: () => import('./pages/Overview.vue'), meta: { title: '概览' } },
  { path: '/departments', component: () => import('./pages/Departments.vue'), meta: { title: '部门', group: '组织与软件', functions: ['org.view'], allApplications: true } },
  { path: '/users', component: () => import('./pages/Users.vue'), meta: { title: '用户', group: '组织与软件', functions: ['org.view'], allApplications: true } },
  { path: '/applications', component: () => import('./pages/Applications.vue'), meta: { title: '软件接入', group: '组织与软件', functions: ['org.view'] } },
  { path: '/authorization', component: () => import('./pages/Authorization.vue'), meta: { title: '全局授权', group: '授权治理', functions: ['authorization.view', 'governance.view'], allDepartments: true } },
  { path: '/constraints', component: () => import('./pages/Constraints.vue'), meta: { title: '授权约束', group: '授权治理', functions: ['authorization.view'], allDepartments: true, allApplications: true } },
  { path: '/audit', component: () => import('./pages/Audit.vue'), meta: { title: '审计日志', group: '安全与审计', functions: ['audit.view'] } },
  { path: '/status', component: () => import('./pages/Status.vue'), meta: { title: '系统状态', group: '安全与审计', functions: ['system.view'] } },
  { path: '/accounts', redirect: '/authorization' },
  { path: '/admin-roles', redirect: '/authorization' },
  { path: '/integration', component: () => import('./pages/Integration.vue'), meta: { title: '接入指南', group: '开发接入' } },
  { path: '/:pathMatch(.*)*', redirect: '/' },
]

const router = createRouter({ history: createWebHashHistory(), routes })
const pinia = createPinia()
router.beforeEach(to => {
  const hub = useHub(pinia)
  if (to.meta.allApplications && hub.me && !hub.me.allApplications) return '/'
  if (to.meta.allDepartments && hub.me && !hub.me.allDepartments) return '/'
  if (to.meta.functions && hub.me && !to.meta.functions.some(fn => hub.can(fn))) return '/'
})
router.afterEach(to => { document.title = `${to.meta.title} · MelonHub 统一权限平台` })

createApp(App).use(pinia).use(router).mount('#app')
