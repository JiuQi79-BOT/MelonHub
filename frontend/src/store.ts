import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { get, session } from './api'
import { functionLabels } from './labels'
import type { AdminFunctionCode, Application, Department, Health, Principal, UserSummary } from './types'

/** Functions that change what every department shares; only accounts over all departments can use them (see AdminFunction). */
const PLATFORM_WIDE = new Set<AdminFunctionCode>(['department.manage', 'application.manage', 'application.credentials', 'role.manage'])
export const PLATFORM_ADMIN_ONLY = new Set<AdminFunctionCode>(['user.manage', 'user.credentials'])

export const useHub = defineStore('hub', () => {
  const me = ref<Principal | null>(null)
  const departments = ref<Department[]>([])
  const applications = ref<Application[]>([])
  type ApplicationSummary = Pick<Application, 'id' | 'name' | 'code' | 'enabled'>
  const summaries = ref<ApplicationSummary[]>([])
  const authorizationApplications = computed(() => can('org.view') ? applications.value : summaries.value)
  async function loadAuthorizationApplications() {
    summaries.value = await get<ApplicationSummary[]>('/admin/authorization/applications')
  }
  const health = ref<Health | null>(null)

  const functions = computed(() => new Set(me.value?.functions ?? []))
  const inApplication = (id?: number) => id === undefined || !!me.value?.allApplications || !!me.value?.applicationIds.includes(id)
  /** null is a record whose department was deleted: only operators over all departments may act on it. */
  const inDepartment = (id?: number | null) => id === undefined || !!me.value?.allDepartments || (id !== null && !!me.value?.departmentIds.includes(id))
  /** Why the operator may not use the function (in that application and department), or '' when it may. */
  function denial(fn: AdminFunctionCode, application?: number, department?: number | null) {
    if (PLATFORM_ADMIN_ONLY.has(fn) && me.value?.role !== 'SUPER_ADMIN' && me.value?.role !== 'ADMIN')
      return '仅超级管理员和平台管理员可执行此操作'
    if (!functions.value.has(fn)) return `当前角色没有“${functionLabels[fn]}”功能`
    if (PLATFORM_WIDE.has(fn) && !me.value?.allDepartments) return `“${functionLabels[fn]}”只对可管理全部部门的管理员开放`
    if (!inApplication(application)) return '当前账号不能管理该软件'
    if (!inDepartment(department)) return '当前账号不能管理该部门'
    return ''
  }
  /** Whether the signed-in role grants the function and the account may use it in that application and department. */
  function can(fn: AdminFunctionCode, application?: number, department?: number | null) { return !!me.value && !denial(fn, application, department) }
  /** Account-wide changes require control of all the user's departments. */
  function canManageUser(departments: number[], fn: AdminFunctionCode = 'user.status') {
    return can(fn) && (!!me.value?.allDepartments || (departments.length > 0 && departments.every(d => inDepartment(d))))
  }

  const departmentName = (id: number | null | undefined) => id ? departments.value.find(d => d.id === id)?.name ?? `部门 #${id}` : '—'
  const applicationName = (id: number | null | undefined) => id ? authorizationApplications.value.find(a => a.id === id)?.name ?? `软件 #${id}` : '—'
  const departmentOptions = computed(() => departments.value.map(d => ({ value: d.id, label: d.name })))
  const applicationOptions = computed(() => authorizationApplications.value.map(a => ({ value: a.id, label: a.enabled ? a.name : `${a.name}（已停用）` })))

  async function loadLists() {
    const [d, a] = await Promise.all([get<Department[]>('/admin/departments'), get<Application[]>('/admin/applications')])
    departments.value = d
    applications.value = a
  }
  async function refreshHealth() {
    // /api/health answers 503 with a JSON body when the database is down, so read the body either way.
    try {
      const response = await fetch('/api/health', { headers: { Accept: 'application/json' } })
      health.value = await response.json() as Health
    } catch {
      health.value = { status: 'DOWN', database: 'UNKNOWN', cache: 'UNKNOWN' }
    }
  }
  // Hand off just the display fields once, without putting personal data in the URL or browser storage.
  let pendingGrant: UserSummary | undefined
  function prepareGrant({ id, name, externalId, enabled }: UserSummary) {
    pendingGrant = { id, name, externalId, enabled }
  }
  function takeGrantTarget(id: number) {
    const target = pendingGrant
    pendingGrant = undefined
    return target?.id === id ? target : undefined
  }
  function signIn(principal: Principal) {
    pendingGrant = undefined
    me.value = principal
  }
  function signOut() {
    pendingGrant = undefined
    session.clear()
    me.value = null
    departments.value = []
    applications.value = []
    summaries.value = []
  }

  return {
    me, departments, applications, health,
    can, denial, inDepartment, canManageUser, departmentName, applicationName, departmentOptions, applicationOptions,
    authorizationApplications, loadAuthorizationApplications, loadLists, refreshHealth, prepareGrant, takeGrantTarget, signIn, signOut,
  }
})
