<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { Modal } from 'ant-design-vue'
import { errorText, get, send } from '../api'
import { isConsoleApplication, recoveryRoleCode, authorizationPath, derivedRolePermissions, governanceStatuses, permissionKinds, permissionTree, type ApplicationPermission,
  type GlobalGovernanceCase, type GlobalRole, type GlobalRoleGrant, type GovernanceDecision, type GovernanceStatus,
  type PermissionKind } from '../authorization'
import { useHub } from '../store'
import Catalog from '../components/AuthorizationCatalog.vue'
import GuardedButton from '../components/GuardedButton.vue'
import PageHead from '../components/PageHead.vue'
import UserPicker from '../components/UserPicker.vue'

const hub = useHub()
const route = useRoute()
const initialUser = hub.takeGrantTarget(Number(route.query.userId))
const canViewAuthorization = hub.can('authorization.view')
const app = ref<number>()
const tab = ref(!canViewAuthorization ? 'governance' : hub.me?.allApplications ? 'roles' : 'permissions')
const builtin = computed(() => isConsoleApplication(hub.authorizationApplications.find(item => item.id === app.value)?.code))
const permissions = ref<ApplicationPermission[]>([]), roles = ref<GlobalRole[]>([]), grants = ref<GlobalRoleGrant[]>([])
const allPermissions = ref<ApplicationPermission[]>([])
const userId = ref<number | number[]>(), grantRole = ref<number>(), expiresAt = ref<string>()
const error = ref(''), busy = ref(false)
const editPermission = ref(false), editRole = ref(false)
const permissionId = ref<number>(), roleId = ref<number>()
const permissionDraft = ref(newPermission()), roleDraft = ref(newRole())
const roleSearch = ref('')
const permissionPanel = ref<HTMLElement>()
const searchText = computed(() => roleSearch.value.trim().toLowerCase())
function matchesNode(title: string, code?: string) {
  return !!searchText.value && [title, code].some(value => value?.toLowerCase().includes(searchText.value))
}
watch(searchText, value => {
  const panel = permissionPanel.value
  if (!panel) return
  if (!value) panel.scrollTop = 0
  else panel.querySelector('.matched')?.scrollIntoView({ block: 'nearest' })
}, { flush: 'post' })
type OperatorScope = { kind: 'PLATFORM' | 'DEPARTMENT' | 'APPLICATION'; targetId?: number }
const operatorScope = ref<OperatorScope>({ kind: 'DEPARTMENT' })
const operatorScopeReady = ref(false)
const validScope = computed(() => operatorScope.value.kind === 'PLATFORM' ||
  !!operatorScope.value.targetId)
const scopeKindOptions = [
  { value: 'PLATFORM', label: '平台范围' },
  { value: 'DEPARTMENT', label: '部门范围' },
  { value: 'APPLICATION', label: '软件范围' },
]
const roleFilter = ref(''), selectionOpen = ref(false), grantsReady = ref(false)
const selection = ref<number[]>([])
const importOpen = ref(false), grantJson = ref('')
const filteredRoles = computed(() => {
  const needle = roleFilter.value.trim().toLowerCase()
  return roles.value.filter(role => !needle || [role.name, role.code].some(text => text.toLowerCase().includes(needle)))
})
watch([roles, () => route.query.roleId], ([values, id]) => {
  if (id) roleFilter.value = values.find(row => row.id === Number(id))?.code ?? ''
}, { immediate: true })
const globalScope = computed(() => canViewAuthorization && !!hub.me?.allApplications && !!hub.me?.allDepartments)
const canViewGrants = computed(() => globalScope.value && hub.can('org.view'))
const scopedUser = computed(() => typeof userId.value === 'number' ? userId.value : undefined)
const courseApp = computed(() => hub.authorizationApplications.find(application => application.code === 'course-project-management'))
const auditDepartments = ref<number[]>([])
const auditScopeLoaded = ref(false), auditScopeSaving = ref(false)
const auditScopePath = computed(() => scopedUser.value && courseApp.value
  ? authorizationPath + '/users/' + scopedUser.value + '/applications/' + courseApp.value.id + '/audit-scope'
  : undefined)
const permissionPath = computed(() => authorizationPath + '/applications/' + app.value + '/permissions')
const rolePath = authorizationPath + '/roles'
const governancePath = authorizationPath + '/governance'
const governanceRows = ref<GlobalGovernanceCase[]>([])
const governanceStatus = ref<GovernanceStatus>()
const governancePage = ref(1), governanceTotal = ref(0)
const reviewDraft = ref<{ userId: number; roleId: number; reason: string }>()
const decisionDraft = ref<{ entry: GlobalGovernanceCase; decision: GovernanceDecision; comment: string }>()
const governanceFilter = Object.entries(governanceStatuses).map(([value, label]) => ({ value, label }))
const decisionLabels = { APPROVE: '批准', REJECT: '驳回', KEEP: '保留', REVOKE: '回收' }
const canViewGovernance = computed(() => !!hub.me?.allDepartments && hub.can('governance.view'))
const kindOptions = Object.entries(permissionKinds).map(([value, label]) => ({ value, label }))
const tree = computed(() => permissionTree(permissions.value, builtin.value))
const configuredRoleOptions = computed(() => roles.value.map(role => ({ label: role.name, value: role.id })))
const eligibleRoles = computed(() => configuredRoleOptions.value.filter(option => roles.value.some(role => role.id === option.value && role.enabled)))
const appTrees = computed(() => [...hub.authorizationApplications]
  .sort((a, b) => Number(isConsoleApplication(b.code)) - Number(isConsoleApplication(a.code)))
  .map(application => ({
    key: 'app-' + application.id, title: application.name, disableCheckbox: true,
    children: permissionTree(allPermissions.value.filter(permission => permission.applicationId === application.id), isConsoleApplication(application.code)),
  })))
const parentOptions = computed(() => permissions.value.filter(permission => permission.id !== permissionId.value && permission.kind !== 'BUTTON')
  .map(permission => ({ value: permission.id, label: permission.name + ' · ' + permissionKinds[permission.kind] })))
const roleOptions = computed(() => configuredRoleOptions.value.filter(option => option.value !== roleId.value))
const enabledApplications = computed(() => new Set(hub.authorizationApplications.filter(application => application.enabled).map(application => application.id)))
const derivedPermissions = computed(() => derivedRolePermissions(roleDraft.value, roles.value, allPermissions.value, enabledApplications.value))
const permissionColumns = [
  { title: '权限', dataIndex: 'name' }, { title: '编码', dataIndex: 'code' }, { title: '类型', key: 'kind' },
  { title: '状态', key: 'status' }, { title: '操作', key: 'actions' },
]
const roleColumns = [
  { title: '角色', dataIndex: 'name' }, { title: '编码', dataIndex: 'code' }, { title: '直接授权', key: 'direct' },
  { title: '状态', key: 'status' }, { title: '操作', key: 'actions' },
]
let permissionSequence = 0, userSequence = 0, governanceSequence = 0
let auditScopeSequence = 0

function newPermission(): Omit<ApplicationPermission, 'id' | 'applicationId'> {
  return { parentId: null, code: '', name: '', kind: 'LOGIN', route: null, sortOrder: 0, enabled: true }
}

function newRole(): Omit<GlobalRole, 'id'> {
  return { code: '', name: '', description: '', enabled: true, parentIds: [], permissionIds: [] }
}

async function loadPermissions() {
  const request = ++permissionSequence
  permissions.value = []
  if (!canViewAuthorization || !app.value) return
  try {
    const result = await get<ApplicationPermission[]>(permissionPath.value)
    if (request === permissionSequence) permissions.value = result
  } catch (exception) {
    if (request === permissionSequence) error.value = errorText(exception)
  }
}

async function loadRoles() {
  if (globalScope.value) roles.value = await get<GlobalRole[]>(rolePath)
}

async function loadGrants() {
  grantsReady.value = false
  const request = ++userSequence
  grants.value = []
  const id = scopedUser.value
  if (!id || !canViewGrants.value) return
  try {
    const result = await get<GlobalRoleGrant[]>(authorizationPath + '/users/' + id + '/roles')
    if (request === userSequence) { grants.value = result; grantsReady.value = true }
  } catch (exception) {
    if (request === userSequence) error.value = errorText(exception)
  }
}

async function loadOperatorScope() {
  const id = scopedUser.value
  operatorScopeReady.value = false
  operatorScope.value = { kind: 'DEPARTMENT' }
  if (!canViewGrants.value || !id || !hub.can('role.manage')) return
  try {
    const current = await get<OperatorScope | null>(authorizationPath + '/console-operators/' + id + '/scope')
    if (scopedUser.value !== id) return
    if (current) {
      operatorScope.value = { kind: current.kind, targetId: current.targetId ?? undefined }
    }
    operatorScopeReady.value = true
  } catch (exception) {
    if (scopedUser.value === id) error.value = errorText(exception)
  }
}

watch([() => hub.applicationOptions, () => route.query.applicationId], ([options, requested]) => {
  const id = Number(requested)
  if (options.some(option => option.value === id)) app.value = id
  else if (!options.some(option => option.value === app.value)) app.value = options[0]?.value
}, { immediate: true })
watch(() => route.query.tab, value => {
  if (typeof value === 'string' && ((canViewAuthorization && ['permissions', 'catalog'].includes(value)) ||
      (globalScope.value && value === 'roles') || (canViewGrants.value && value === 'grants') ||
      (value === 'governance' && canViewGovernance.value))) tab.value = value
}, { immediate: true })
watch(() => route.query.userId, value => {
  const parsed = Number(value)
  if (Number.isSafeInteger(parsed) && parsed > 0) userId.value = parsed
}, { immediate: true })
watch(app, () => { editPermission.value = false; void loadPermissions() }, { immediate: true })
watch(scopedUser, () => { selectionOpen.value = false; grantRole.value = undefined; expiresAt.value = undefined; void loadGrants(); void loadOperatorScope() }, { immediate: true })
watch(auditScopePath, () => { void loadAuditScope() }, { immediate: true })
watch(globalScope, () => { void run(loadRoles) }, { immediate: true })
watch([tab, governancePage, governanceStatus, canViewGovernance], () => {
  if (tab.value === 'governance' && canViewGovernance.value) void run(loadGovernance)
}, { immediate: true })

async function run(task: () => Promise<void>) {
  error.value = ''
  busy.value = true
  try { await task() } catch (exception) { error.value = errorText(exception) } finally { busy.value = false }
}

function openPermission(item?: ApplicationPermission) {
  permissionId.value = item?.id
  permissionDraft.value = item
    ? { code: item.code, name: item.name, kind: item.kind, parentId: item.parentId, route: item.route, sortOrder: item.sortOrder, enabled: item.enabled }
    : newPermission()
  if (!item && permissions.value.some(permission => permission.kind === 'LOGIN')) permissionDraft.value.kind = 'PAGE'
  editPermission.value = true
}

const savePermission = () => run(async () => {
  const id = permissionId.value
  const body = permissionDraft.value
  await send(id ? 'PUT' : 'POST', id ? permissionPath.value + '/' + id : permissionPath.value,
    { ...body, parentId: body.kind === 'LOGIN' ? null : body.parentId ?? null })
  editPermission.value = false
  await loadPermissions()
})

function openRole(item?: GlobalRole) {
  void run(async () => {
    const trees = await Promise.all(hub.authorizationApplications.map(application => get<ApplicationPermission[]>(
      authorizationPath + '/applications/' + application.id + '/permissions')))
    allPermissions.value = trees.flat()
    roleId.value = item?.id
    roleDraft.value = item
      ? { code: item.code, name: item.name, description: item.description, enabled: item.enabled,
          parentIds: [...item.parentIds], permissionIds: [...item.permissionIds] }
      : newRole()
    roleSearch.value = ''
    editRole.value = true
  })
}

function selectPermissions(keys: unknown) {
  const checked = Array.isArray(keys) ? keys : (keys as { checked: unknown[] }).checked
  roleDraft.value.permissionIds = checked.filter((id): id is number => typeof id === 'number')
}

const saveRole = () => run(async () => {
  const id = roleId.value
  await send(id ? 'PUT' : 'POST', id ? rolePath + '/' + id : rolePath, roleDraft.value)
  editRole.value = false
  await loadRoles()
})

function remove(title: string, content: string, path: string, reload: () => Promise<void>) {
  Modal.confirm({ title, content, onOk: () => run(async () => { await send('DELETE', path); await reload() }) })
}

function editSelection() {
  selection.value = grants.value.filter(grant => !grant.expiresAt || Date.parse(grant.expiresAt) > Date.now()).map(grant => grant.roleId)
  selectionOpen.value = true
}
async function replaceSelection() {
  const id = scopedUser.value
  if (!id || !grantsReady.value) return
  await run(async () => {
    await send('PUT', authorizationPath + '/users/' + id + '/roles', { roleIds: selection.value })
    selectionOpen.value = false
    await loadGrants()
  })
}
async function importGrants() {
  await run(async () => {
    const rows: unknown = JSON.parse(grantJson.value)
    if (!Array.isArray(rows) || !rows.length || rows.length > 500 || rows.some(row =>
      !row || typeof row.externalId !== 'string' || !row.externalId.trim() || typeof row.roleCode !== 'string' ||
      !row.roleCode.trim() || Object.keys(row).some(key => !['externalId', 'roleCode', 'expiresAt'].includes(key)))) {
      throw new Error('请填写 1 至 500 条分配记录，每条包含 externalId、roleCode 和可选的 expiresAt')
    }
    const result = await send<{ created: number; updated: number; unchanged: number }>('POST',
      authorizationPath + '/role-grants/import', { grants: rows })
    importOpen.value = false
    grantJson.value = ''
    Modal.success({ title: '导入完成', content: '新增 ' + result.created + ' 条，更新 ' + result.updated + ' 条，未变更 ' + result.unchanged + ' 条' })
    await loadGrants()
  })
}
const assign = () => run(async () => {
  if (!scopedUser.value || !grantRole.value) return
  await send('PUT', authorizationPath + '/users/' + scopedUser.value + '/roles/' + grantRole.value, { expiresAt: expiresAt.value ?? null })
  grantRole.value = undefined
  expiresAt.value = undefined
  await loadGrants()
})

const saveOperatorScope = () => run(async () => {
  if (!scopedUser.value || !operatorScopeReady.value || !validScope.value) return
  const { kind, targetId } = operatorScope.value
    const body = { kind, targetId: kind === 'PLATFORM' ? null : targetId }
  await send('PUT', authorizationPath + '/console-operators/' + scopedUser.value + '/scope', body)
})

async function loadAuditScope() {
  const request = ++auditScopeSequence
  const path = auditScopePath.value
  auditScopeLoaded.value = false
  auditDepartments.value = []
  if (!canViewGrants.value || !path || !hub.can('role.manage')) return
  try {
    const response = await get<{ departmentIds: number[] }>(path)
    if (request === auditScopeSequence) {
      auditDepartments.value = response.departmentIds
      auditScopeLoaded.value = true
    }
  } catch (exception) {
    if (request === auditScopeSequence) error.value = errorText(exception)
  }
}

async function saveAuditScope() {
  const path = auditScopePath.value
  if (!path || !auditScopeLoaded.value || auditScopeSaving.value) return
  auditScopeSaving.value = true
  error.value = ''
  try {
    await send('PUT', path, { departmentIds: [...auditDepartments.value] })
  } catch (exception) {
    if (path === auditScopePath.value) error.value = errorText(exception)
  } finally {
    auditScopeSaving.value = false
  }
}

async function loadGovernance() {
  const request = ++governanceSequence
  const result = await get<{ items: GlobalGovernanceCase[]; total: number }>(governancePath,
    { status: governanceStatus.value, page: governancePage.value, size: 20 })
  if (request !== governanceSequence) return
  governanceRows.value = result.items
  governanceTotal.value = result.total
}

function openReview(roleId: number) {
  if (scopedUser.value) reviewDraft.value = { userId: scopedUser.value, roleId, reason: '' }
}

const submitReview = () => run(async () => {
  if (!reviewDraft.value?.reason.trim()) return
  await send('POST', governancePath + '/reviews', reviewDraft.value)
  reviewDraft.value = undefined
  tab.value = 'governance'
})

function openDecision(entry: GlobalGovernanceCase, decision: GovernanceDecision) {
  decisionDraft.value = { entry, decision, comment: '' }
}

const submitDecision = () => run(async () => {
  const draft = decisionDraft.value
  if (!draft) return
  await send('POST', governancePath + '/' + draft.entry.id + '/decision',
    { decision: draft.decision, comment: draft.comment, applicationIds: draft.entry.applicationIds })
  decisionDraft.value = undefined
  await loadGovernance()
})
</script>

<template>
  <PageHead title="全局授权" description="全局角色统一分配给用户，应用权限决定可执行的操作。部门只限定组织关系和数据范围。" />
  <a-alert v-if="error" type="error" show-icon :message="error" class="authorization-space" />
  <a-tabs v-model:activeKey="tab">
    <a-tab-pane v-if="globalScope" key="roles" tab="全局角色">
      <a-input-search v-model:value="roleFilter" placeholder="查找角色名称或编码" allow-clear class="authorization-select authorization-space" />
        <GuardedButton fn="authorization.configure" type="primary" class="authorization-space" @click="openRole()">新建全局角色</GuardedButton>
      <a-table :data-source="filteredRoles" :columns="roleColumns" size="small" row-key="id">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'direct'">{{ record.permissionIds.length }} 项</template>
          <template v-if="column.key === 'status'">{{ record.enabled ? '启用' : '停用' }}</template>
          <template v-if="column.key === 'actions'">
            <a-tag v-if="record.code === recoveryRoleCode" color="blue">内置恢复角色</a-tag>
            <a-space v-else wrap>
              <GuardedButton fn="authorization.configure" size="small" @click="openRole(record as GlobalRole)">编辑</GuardedButton>
              <GuardedButton fn="authorization.configure" danger size="small"
                             @click="remove('删除全局角色', record.name, rolePath + '/' + record.id, loadRoles)">删除</GuardedButton>
            </a-space>
          </template>
        </template>
      </a-table>
    </a-tab-pane>
    <a-tab-pane v-if="canViewGrants" key="grants" tab="用户角色">
      <a-space wrap class="authorization-space">
        <UserPicker v-model:value="userId" :initial-user="initialUser" class="authorization-select authorization-user" />
        <a-select v-model:value="grantRole" :options="eligibleRoles" class="authorization-select" placeholder="选择全局角色" />
        <a-date-picker v-model:value="expiresAt" show-time value-format="YYYY-MM-DDTHH:mm:ssZ" placeholder="到期时间（可空）" />
        <GuardedButton fn="authorization.assign" type="primary" :disabled="!scopedUser || !grantRole" :loading="busy" @click="assign">保存分配</GuardedButton>
          <GuardedButton fn="authorization.assign" :disabled="!grantsReady || busy" @click="editSelection">组合分配</GuardedButton>
          <GuardedButton v-if="hub.can('authorization.import')" fn="authorization.assign" @click="importOpen = true">批量导入</GuardedButton>
      </a-space>
      <a-table :data-source="grants" row-key="grantId" size="small"
               :columns="[{ title: '角色', key: 'role' }, { title: '到期时间', key: 'expires' }, { title: '授予人', dataIndex: 'grantedBy' }, { title: '操作', key: 'actions' }]">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'role'">{{ roles.find(role => role.id === record.roleId)?.name ?? record.roleId }}</template>
          <template v-if="column.key === 'expires'">{{ record.expiresAt ? new Date(record.expiresAt).toLocaleString() : '永久' }}</template>
          <template v-if="column.key === 'actions'">
            <a-space wrap>
              <GuardedButton fn="review.manage" size="small" @click="openReview(record.roleId)">发起复核</GuardedButton>
              <GuardedButton fn="authorization.assign" danger size="small"
                             @click="remove('撤销角色分配', roles.find(role => role.id === record.roleId)?.name ?? '', authorizationPath + '/users/' + scopedUser + '/roles/' + record.roleId, loadGrants)">撤销</GuardedButton>
            </a-space>
          </template>
        </template>
      </a-table>
      <a-card v-if="hub.can('role.manage')" title="平台管理范围" size="small" class="authorization-space">
        <p class="muted">授予平台角色后还需设置管理范围。应用范围只管理指定应用，不能管理组织用户或部门。</p>
        <a-space wrap>
          <a-select v-model:value="operatorScope.kind" :options="scopeKindOptions" class="authorization-select"
                    @change="operatorScope.targetId = undefined" />
          <a-select v-if="operatorScope.kind === 'DEPARTMENT'" v-model:value="operatorScope.targetId"
                    :options="hub.departmentOptions" class="authorization-select" placeholder="选择部门" />
          <a-select v-if="operatorScope.kind === 'APPLICATION'" v-model:value="operatorScope.targetId"
                    :options="hub.applicationOptions" class="authorization-select" placeholder="选择软件" />
          <GuardedButton fn="role.manage" :disabled="!scopedUser || !operatorScopeReady || !validScope"
                         :loading="busy" @click="saveOperatorScope">保存管理范围</GuardedButton>
        </a-space>
      </a-card>
      <a-card v-if="courseApp && hub.can('role.manage')" title="课程审计部门范围" size="small" class="authorization-space">
        <a-space wrap>
          <a-select v-model:value="auditDepartments" mode="multiple" allow-clear show-search option-filter-prop="label"
                    :options="hub.departmentOptions" :disabled="!auditScopeLoaded || auditScopeSaving"
                    class="authorization-select" placeholder="选择可读取审计日志的部门" />
          <GuardedButton fn="role.manage" :disabled="!auditScopeLoaded || auditDepartments.length > 200"
                         :loading="auditScopeSaving" @click="saveAuditScope">保存审计范围</GuardedButton>
        </a-space>
      </a-card>
    </a-tab-pane>
    <a-tab-pane v-if="canViewAuthorization" key="permissions" tab="应用权限树">
      <a-space wrap class="authorization-space">
        <a-select v-model:value="app" :options="hub.applicationOptions" class="authorization-select" placeholder="选择应用" />
        <GuardedButton v-if="!builtin" fn="authorization.configure" :app="app" :dept="null" :disabled="!app" type="primary" @click="openPermission()">新建权限</GuardedButton>
      </a-space>
      <a-alert v-if="builtin" type="info" show-icon class="authorization-space" message="平台内置权限"
               description="在全局角色中勾选菜单和按钮，再把角色分配给用户。菜单控制可见页面，按钮控制操作，API 目录可查看相应的后端校验。" />
      <a-tree v-if="tree.length" :tree-data="tree" default-expand-all :show-line="true" :selectable="false" :key="app" class="authorization-space">
        <template #title="{ title, code }"><span>{{ title }}</span> <code v-if="code" class="permission-code">{{ code }}</code></template>
      </a-tree>
      <a-table v-if="!builtin" :data-source="permissions" :columns="permissionColumns" size="small" row-key="id" :pagination="false">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'kind'">{{ permissionKinds[(record as ApplicationPermission).kind] }}</template>
          <template v-if="column.key === 'status'">{{ record.enabled ? '启用' : '停用' }}</template>
          <template v-if="column.key === 'actions'">
            <a-space wrap>
              <GuardedButton fn="authorization.configure" :app="app" :dept="null" size="small" @click="openPermission(record as ApplicationPermission)">编辑</GuardedButton>
              <GuardedButton fn="authorization.configure" :app="app" :dept="null" danger size="small"
                             @click="remove('删除权限', record.name, permissionPath + '/' + record.id, loadPermissions)">删除</GuardedButton>
            </a-space>
          </template>
        </template>
      </a-table>
    </a-tab-pane>
    <a-tab-pane v-if="canViewAuthorization" key="catalog" tab="API 目录">
      <a-select v-model:value="app" :options="hub.applicationOptions" class="authorization-select authorization-space" placeholder="选择应用" />
      <Catalog v-if="app" :builtin="builtin" :application-id="app" :permissions="permissions" />
    </a-tab-pane>
    <a-tab-pane v-if="canViewGovernance" key="governance" tab="全局申请与复核">
      <a-select v-model:value="governanceStatus" allow-clear placeholder="全部状态" :options="governanceFilter"
                class="authorization-select authorization-space" @change="governancePage = 1" />
      <a-table :data-source="governanceRows" :loading="busy" row-key="id" size="small" :pagination="false"
               :columns="[{ title: '角色', dataIndex: 'roleCode' }, { title: '用户 ID', dataIndex: 'userId' },
                  { title: '影响应用', key: 'applications' }, { title: '原因', dataIndex: 'reason' },
                  { title: '状态', key: 'state' }, { title: '操作', key: 'actions' }]">
        <template #bodyCell="{ column, record }">
          <a-space v-if="column.key === 'applications'" wrap>
            <a-tag v-for="id in record.applicationIds" :key="id">{{ hub.applicationName(id) }}</a-tag>
          </a-space>
          <template v-if="column.key === 'state'">
            {{ governanceStatuses[(record as GlobalGovernanceCase).status] }}
            <div v-if="record.decisionComment">{{ record.decisionComment }}</div>
          </template>
          <a-space v-if="column.key === 'actions' && record.status === 'PENDING'" wrap>
            <GuardedButton fn="request.approve" size="small" @click="openDecision(record as GlobalGovernanceCase, 'APPROVE')">批准</GuardedButton>
            <GuardedButton fn="request.approve" size="small" @click="openDecision(record as GlobalGovernanceCase, 'REJECT')">驳回</GuardedButton>
          </a-space>
          <a-space v-if="column.key === 'actions' && record.status === 'OPEN'" wrap>
            <GuardedButton fn="review.manage" size="small" @click="openDecision(record as GlobalGovernanceCase, 'KEEP')">保留</GuardedButton>
            <GuardedButton fn="review.manage" danger size="small" @click="openDecision(record as GlobalGovernanceCase, 'REVOKE')">回收</GuardedButton>
          </a-space>
        </template>
      </a-table>
      <a-pagination v-model:current="governancePage" :total="governanceTotal" :page-size="20" :show-size-changer="false" />
    </a-tab-pane>
  </a-tabs>
    <a-modal v-model:open="selectionOpen" title="组合分配全局角色" ok-text="保存全部角色" :confirm-loading="busy" @ok="replaceSelection">
      <p>一次选择用户应持有的全部角色，可同时满足共现规则。未选中的角色将被撤销，新角色长期有效，已有有效角色保留到期时间。</p>
      <a-select v-model:value="selection" mode="multiple" :options="eligibleRoles" option-filter-prop="label" style="width:100%" />
      <a-alert v-if="error" type="error" show-icon :message="error" />
    </a-modal>
    <a-modal v-model:open="importOpen" title="按外部标识批量导入全局角色" ok-text="提交分配" :confirm-loading="busy" @ok="importGrants">
      <p>使用 JSON 数组，每次最多 500 条。不传 expiresAt 表示长期授权。请先核对已有分配的到期时间。</p>
      <a-textarea v-model:value="grantJson" :rows="8" placeholder='[{"externalId":"SG000001","roleCode":"student"}]' />
      <a-alert v-if="error" type="error" show-icon :message="error" />
    </a-modal>
  <a-modal :open="!!reviewDraft" title="发起全局授权复核" :confirm-loading="busy"
           :ok-button-props="{ disabled: !reviewDraft?.reason.trim() }" @ok="submitReview" @cancel="reviewDraft = undefined">
    <a-form-item v-if="reviewDraft" label="复核原因" required><a-textarea v-model:value="reviewDraft.reason" :maxlength="500" /></a-form-item>
  </a-modal>
  <a-modal :open="!!decisionDraft" :title="decisionDraft ? decisionLabels[decisionDraft.decision] + '全局角色' : ''"
           :confirm-loading="busy" @ok="submitDecision" @cancel="decisionDraft = undefined">
    <a-form v-if="decisionDraft" layout="vertical">
      <a-form-item label="影响应用">
        <a-tag v-for="id in decisionDraft.entry.applicationIds" :key="id">{{ hub.applicationName(id) }}</a-tag>
      </a-form-item>
      <a-form-item v-if="decisionDraft.decision === 'APPROVE'" label="申请期限">
        {{ decisionDraft.entry.durationDays ? decisionDraft.entry.durationDays + ' 天' : '永久' }}
      </a-form-item>
      <a-form-item label="处理说明"><a-textarea v-model:value="decisionDraft.comment" :maxlength="500" /></a-form-item>
    </a-form>
  </a-modal>
  <a-modal v-model:open="editPermission" :title="permissionId ? '编辑权限' : '新建权限'"
           :confirm-loading="busy" :ok-button-props="{ disabled: !permissionDraft.code || !permissionDraft.name
             || (permissionDraft.kind !== 'LOGIN' && !permissionDraft.parentId) }" @ok="savePermission">
    <a-alert v-if="error" :message="error" type="error" show-icon />
    <a-form layout="vertical">
      <a-form-item label="权限编码" required><a-input v-model:value="permissionDraft.code" :maxlength="100" /></a-form-item>
      <a-form-item label="名称" required><a-input v-model:value="permissionDraft.name" :maxlength="100" /></a-form-item>
      <a-form-item label="类型"><a-select v-model:value="permissionDraft.kind" :options="kindOptions" :disabled="!!permissionId" /></a-form-item>
      <a-form-item v-if="permissionDraft.kind !== 'LOGIN'" label="上级权限" required>
        <a-select v-model:value="permissionDraft.parentId" :options="parentOptions" show-search option-filter-prop="label" />
      </a-form-item>
      <a-form-item label="页面标识"><a-input v-model:value="permissionDraft.route" :maxlength="500" /></a-form-item>
      <a-form-item label="排序"><a-input-number v-model:value="permissionDraft.sortOrder" :min="0" /></a-form-item>
      <a-form-item label="启用"><a-switch v-model:checked="permissionDraft.enabled" /></a-form-item>
    </a-form>
  </a-modal>
  <a-modal v-model:open="editRole" width="720px" centered destroy-on-close
           :body-style="{ maxHeight: 'calc(100dvh - 164px)', overflowY: 'auto' }"
           :title="roleId ? '编辑全局角色' : '新建全局角色'" :confirm-loading="busy"
           :ok-button-props="{ disabled: !roleDraft.code || !roleDraft.name }" @ok="saveRole">
    <a-alert v-if="error" :message="error" type="error" show-icon />
    <a-form layout="vertical">
      <div class="role-fields">
        <a-form-item label="角色编码" required><a-input v-model:value="roleDraft.code" :maxlength="100" /></a-form-item>
        <a-form-item label="名称" required><a-input v-model:value="roleDraft.name" :maxlength="100" /></a-form-item>
        <a-form-item label="启用"><a-switch v-model:checked="roleDraft.enabled" /></a-form-item>
      </div>
      <div class="role-fields role-details">
        <a-form-item label="说明"><a-input v-model:value="roleDraft.description" :maxlength="500" /></a-form-item>
        <a-form-item label="继承角色"><a-select v-model:value="roleDraft.parentIds" mode="multiple" :options="roleOptions" /></a-form-item>
      </div>
      <a-form-item>
        <template #label>直接勾选权限</template>
        <p class="muted">菜单和按钮独立勾选。需要在页面操作时，请同时授予对应菜单。分组与页面由子项自动推导。</p>
        <a-input v-model:value="roleSearch" allow-clear placeholder="按名称或平台权限编码查找" />
        <div ref="permissionPanel" class="role-permissions" role="region" aria-label="按应用分配权限" tabindex="0">
          <a-tree :tree-data="appTrees" checkable check-strictly :selectable="false" default-expand-all
                  :checked-keys="{ checked: roleDraft.permissionIds, halfChecked: [] }" @check="selectPermissions">
            <template #title="{ title, code }">
              <span :class="{ matched: matchesNode(title, code) }">
                <span>{{ title }}</span> <code v-if="code" class="permission-code">{{ code }}</code>
              </span>
            </template>
          </a-tree>
        </div>
      </a-form-item>
      <div class="role-count">已直接勾选 {{ roleDraft.permissionIds.length }} 项，自动推导 {{ derivedPermissions.length }} 项</div>
      <a-space v-if="derivedPermissions.length" wrap>
        <a-tag v-for="permission in derivedPermissions" :key="permission.id">{{ hub.applicationName(permission.applicationId) }} · {{ permission.name }}</a-tag>
      </a-space>
    </a-form>
  </a-modal>
</template>

<style scoped>
.permission-code { font-size: 12px; opacity: .76; overflow-wrap: anywhere; }
.role-fields { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) auto; gap: 0 16px; }
.role-fields :deep(.ant-form-item) { margin-bottom: 12px; min-width: 0; }
.role-details { grid-template-columns: repeat(2, minmax(0, 1fr)); }
.role-permissions { max-height: clamp(190px, 35vh, 390px); overflow: auto; margin-top: 8px; overscroll-behavior: contain; }
.role-count { margin-bottom: 6px; font-weight: 500; }
.matched { background: #ffef9f; color: #43370a; border-radius: 3px; }
@media (max-width: 560px) {
  .role-fields { grid-template-columns: minmax(0, 1fr) auto; }
  .role-fields > :first-child { grid-column: 1 / -1; }
  .role-details { grid-template-columns: minmax(0, 1fr); }
  .role-permissions :deep(.ant-tree-indent-unit) { width: 10px; }
}
.authorization-space { margin-bottom: 12px; }
.authorization-space :deep(.ant-space-item) { max-width: 100%; min-width: 0; }
.authorization-select { width: 240px; max-width: 100%; }
.authorization-user { width: 320px; }
</style>
