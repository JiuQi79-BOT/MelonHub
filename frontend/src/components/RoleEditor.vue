<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { AppstoreOutlined, FileSearchOutlined, SearchOutlined, ArrowRightOutlined } from '@ant-design/icons-vue'
import { filterPermissionTree, isConsoleApplication, permissionKinds, permissionTree, rolePermissionSources,
  type ApplicationPermission, type GlobalRole } from '../authorization'
import { isPhone } from '../responsive'
import type { Application } from '../types'

type Draft = Omit<GlobalRole, 'id'>
type RoleApp = Pick<Application, 'id' | 'name' | 'code' | 'enabled'>
const props = defineProps<{
  role?: GlobalRole
  roles: GlobalRole[]
  applications: RoleApp[]
  permissions: ApplicationPermission[]
  saving: boolean
  error: string
}>()
const emit = defineEmits<{ save: [draft: Draft]; cancel: [] }>()
const draft = reactive<Draft>({
  code: props.role?.code ?? '', name: props.role?.name ?? '', description: props.role?.description ?? '',
  enabled: props.role?.enabled ?? true, parentIds: [...(props.role?.parentIds ?? [])],
  permissionIds: [...(props.role?.permissionIds ?? [])],
})
const roleOptions = computed(() => props.roles.filter(role => role.id !== props.role?.id)
  .map(role => ({ value: role.id, label: role.name + (role.enabled ? '' : '（已停用）') })))
const byRole = computed(() => new Map(props.roles.map(role => [role.id, role.name])))
const selected = computed(() => new Set(draft.permissionIds))
const enabledApps = computed(() => new Set(props.applications.filter(app => app.enabled).map(app => app.id)))
const sources = computed(() => rolePermissionSources(draft, props.roles, props.permissions, enabledApps.value))
const catalog = computed(() => {
  const byApp = new Map<number, ApplicationPermission[]>()
  for (const node of props.permissions) {
    const list = byApp.get(node.applicationId) ?? []
    list.push(node)
    byApp.set(node.applicationId, list)
  }
  return [...props.applications]
    .sort((a, b) => Number(isConsoleApplication(b.code)) - Number(isConsoleApplication(a.code)))
    .map(app => ({ ...app, nodes: byApp.get(app.id) ?? [] }))
})
const groups = computed(() => catalog.value.map(app => {
  const assigned = app.nodes.filter(node => selected.value.has(node.id))
  const effective = app.nodes.filter(node => sources.value.has(node.id))
  const inherited = effective.some(node => sources.value.get(node.id)?.inheritedFrom.length)
  const detail = !app.enabled ? '已停用' : inherited ? effective.length + ' 项生效，含角色继承' : app.code
  return { ...app, count: assigned.length, detail, effective,
    inactive: assigned.filter(node => !sources.value.has(node.id)) }
}))
const selectedApps = computed(() => groups.value.filter(app => app.count > 0))
const effectiveApps = computed(() => groups.value.filter(app => app.effective.length))
const previewApps = computed(() => groups.value.filter(app => app.effective.length || app.count))
const preview = ref(false)
const activeId = ref((selectedApps.value[0] ?? effectiveApps.value[0] ?? catalog.value[0])?.id)
const active = computed(() => catalog.value.find(app => app.id === activeId.value))
const appQuery = ref('')
const query = ref('')
const onlySelected = ref(false)
const expanded = ref<number[]>([])
const panel = ref<HTMLElement>()
const visibleApps = computed(() => {
  const text = appQuery.value.trim().toLowerCase()
  return groups.value.filter(app => !text || [app.code, app.name].some(value => value.toLowerCase().includes(text)))
})
const tree = computed(() => permissionTree(active.value?.nodes ?? [], isConsoleApplication(active.value?.code)))
const filtered = computed(() => filterPermissionTree(tree.value, query.value, onlySelected.value ? selected.value : null))
watch(activeId, () => { query.value = ''; onlySelected.value = false })
watch([active, query, onlySelected], () => {
  expanded.value = active.value?.nodes.map(node => node.id) ?? []
  if (panel.value) panel.value.scrollTop = 0
}, { immediate: true })

// A tree check event is scoped to the rendered nodes. Apply just that change to the full draft.
function checkPermission(_keys: unknown, change: { checked: boolean; node: { key: unknown } }) {
  const key = Number(change.node.key)
  if (!active.value?.nodes.some(node => node.id === key)) return
  const ids = new Set(draft.permissionIds)
  if (change.checked) ids.add(key)
  else ids.delete(key)
  draft.permissionIds = [...ids]
}

function inheritedNames(id: number) {
  return sources.value.get(id)?.inheritedFrom.map(key => byRole.value.get(key)).join('、')
}

function returnToApp(id: number) {
  appQuery.value = ''
  query.value = ''
  onlySelected.value = false
  activeId.value = id
  preview.value = false
}
</script>

<template>
  <a-modal open width="1024px" centered :mask-closable="false" :closable="!saving" :keyboard="!saving"
           :body-style="{ maxHeight: isPhone ? 'calc(100dvh - 194px)' : 'calc(100dvh - 164px)', overflowY: 'auto' }"
           :title="preview ? '权限预览' : role ? '编辑全局角色' : '新建全局角色'" @cancel="emit('cancel')">
    <a-alert v-if="error" type="error" :message="error" show-icon class="editor-alert" />
    <div v-show="!preview">
      <a-form layout="vertical" :disabled="saving">
        <div class="role-fields">
          <a-form-item label="角色编码" required><a-input v-model:value="draft.code" :maxlength="100" placeholder="例如 course.manager" /></a-form-item>
          <a-form-item label="角色名称" required><a-input v-model:value="draft.name" :maxlength="100" placeholder="例如 教学管理员" /></a-form-item>
          <a-form-item label="继承角色">
            <a-select v-model:value="draft.parentIds" mode="multiple" :options="roleOptions" placeholder="选择已有角色" allow-clear
                      :max-tag-count="1" option-filter-prop="label" />
          </a-form-item>
          <a-form-item label="启用"><a-switch v-model:checked="draft.enabled" /></a-form-item>
          <a-form-item label="说明" class="description"><a-input v-model:value="draft.description" :maxlength="500" placeholder="选填" /></a-form-item>
        </div>
      </a-form>
      <div class="picker">
        <nav v-if="!isPhone" aria-label="应用列表" class="applications">
          <div class="app-heading"><b>应用列表</b><span>已勾选</span></div>
          <a-input v-if="groups.length > 6" v-model:value="appQuery" size="small" placeholder="搜索应用" allow-clear />
          <div class="app-buttons">
            <button v-for="app in visibleApps" :key="app.id" class="app-item" type="button"
                    :aria-pressed="app.id === activeId" :title="app.name + ' · ' + app.code" @click="activeId = app.id">
              <AppstoreOutlined />
              <span class="app-name">{{ app.name }}<small>{{ app.detail }}</small></span>
              <span class="app-count">{{ app.count }}</span>
            </button>
            <div v-if="!visibleApps.length" class="hint">未找到应用</div>
          </div>
        </nav>
        <a-select v-else v-model:value="activeId" class="mobile-app" show-search option-filter-prop="label" aria-label="切换应用"
                  :options="groups.map(app => ({ value: app.id, label: app.name + (app.enabled ? '' : '（已停用）') + ' · 已选 ' + app.count + ' 项' + (app.effective.length ? ' · 生效 ' + app.effective.length + ' 项' : '') }))" />
        <section class="permissions" aria-label="直接勾选权限">
          <div class="tools">
            <a-input v-model:value="query" allow-clear placeholder="搜索权限名称或编码" aria-label="搜索权限名称或编码">
              <template #prefix><SearchOutlined /></template>
            </a-input>
            <a-checkbox v-model:checked="onlySelected">仅看已选</a-checkbox>
          </div>
          <div v-if="!draft.enabled || active?.enabled === false" class="hint inactive">
            {{ !draft.enabled ? '角色已停用' : '应用已停用' }}，当前配置不会生效。
          </div>
          <div ref="panel" class="role-permissions" role="region" aria-label="当前应用权限" tabindex="0">
            <a-tree v-if="filtered.length" :tree-data="filtered" :disabled="saving" v-model:expanded-keys="expanded"
                    checkable check-strictly :selectable="false" block-node
                    :checked-keys="{ checked: draft.permissionIds, halfChecked: [] }" @check="checkPermission">
              <template #title="{ permission: node }">
                <div class="node">
                  <span class="kind">{{ permissionKinds[(node as ApplicationPermission).kind] }}</span>
                  <span>{{ node.name }}</span>
                  <code>{{ node.code }}</code>
                  <span v-if="!node.enabled" class="inactive">已停用</span>
                  <span v-else-if="selected.has(node.id) && !sources.has(node.id)" class="inactive">未生效</span>
                  <span v-if="selected.has(node.id)" class="origin direct">直接授权</span>
                  <span v-if="sources.get(node.id)?.inheritedFrom.length" class="origin inherited"
                        :title="inheritedNames(node.id)">角色继承</span>
                  <span v-else-if="!selected.has(node.id) && sources.has(node.id)" class="origin implied">自动推导</span>
                </div>
              </template>
            </a-tree>
            <div v-else class="empty">
              {{ query.trim() ? '没有匹配的权限' : onlySelected ? '此应用暂无直接勾选的权限' : '此应用暂无权限' }}
              <a-button v-if="query || onlySelected" type="link" @click="query = ''; onlySelected = false">清除筛选</a-button>
            </div>
          </div>
          <div class="hint">菜单和按钮独立勾选。切换应用会保留选择，保存时一起提交。</div>
        </section>
      </div>
    </div>
    <section v-if="preview" class="preview" aria-label="各应用的权限预览">
      <div class="preview-heading">
        <b>{{ draft.name || draft.code || '当前角色' }}</b>
        <span>{{ effectiveApps.length }} 个应用中共 {{ sources.size }} 项生效</span>
      </div>
      <p class="hint">预览按角色和应用启用状态计算，实际操作还受用户管理范围及业务规则限制。</p>
      <div v-if="!previewApps.length" class="empty">此角色尚未配置或继承任何权限</div>
      <section v-for="app in previewApps" :key="app.id" class="preview-group">
        <div class="preview-bar">
          <b>{{ app.name }}</b><span>{{ app.effective.length }} 项生效</span>
          <a-button type="link" size="small" @click="returnToApp(app.id)">调整权限</a-button>
        </div>
        <div v-for="node in [...app.effective, ...app.inactive]" :key="node.id" class="preview-row">
          <span class="kind">{{ permissionKinds[node.kind] }}</span>
          <span>{{ node.name }}</span><code>{{ node.code }}</code>
          <div class="origins">
            <span v-if="selected.has(node.id)" class="origin direct">直接授权</span>
            <span v-if="!sources.has(node.id)" class="inactive">未生效</span>
            <span v-else-if="sources.get(node.id)?.inheritedFrom.length" class="origin inherited">角色继承 · {{ inheritedNames(node.id) }}</span>
            <span v-else-if="!selected.has(node.id)" class="origin implied">自动推导</span>
          </div>
        </div>
      </section>
    </section>
    <template #footer>
      <div class="role-footer">
        <div class="total" aria-live="polite">
          已勾选 <b>{{ selectedApps.length }}</b> 个应用，共 <b>{{ selected.size }}</b> 项权限
        </div>
        <div class="actions">
          <a-button :disabled="saving" @click="preview = !preview">
            <template #icon><ArrowRightOutlined v-if="preview" :rotate="180" /><FileSearchOutlined v-else /></template>
            {{ preview ? '返回编辑' : '权限预览' }}
          </a-button>
          <a-button :disabled="saving" @click="emit('cancel')">取消</a-button>
          <a-button type="primary" :loading="saving" :disabled="!draft.name.trim() || !draft.code.trim()" @click="emit('save', draft)">保存</a-button>
        </div>
      </div>
    </template>
  </a-modal>
</template>

<style scoped>
.editor-alert { margin-bottom: 10px; }
.role-fields { display: grid; grid-template-columns: 1fr 1fr 1.25fr auto; gap: 0 16px; }
.role-fields :deep(.ant-form-item) { margin-bottom: 12px; min-width: 0; }
.description { grid-column: 1 / -1; }
.picker {
  --panel-height: clamp(310px, 100dvh - 430px, 540px);
  --tint: color-mix(in srgb, var(--mh-accent) 9%, var(--mh-elevated));
  display: grid; grid-template-columns: 252px minmax(0, 1fr);
  border: 1px solid var(--mh-border); border-radius: 10px; overflow: hidden;
}
.applications { display: flex; flex-direction: column; gap: 10px; padding: 14px 10px; background: var(--mh-surface-2); border-right: 1px solid var(--mh-border); height: var(--panel-height); }
.app-heading, .app-item, .tools, .role-footer, .actions, .preview-bar, .preview-heading, .origins { display: flex; align-items: center; gap: 8px; }
.app-heading { justify-content: space-between; margin: 0 8px; }
.app-heading span, .hint, .kind, .preview-bar > span { color: var(--mh-text-3); font-size: 12px; }
.app-buttons { overflow-y: auto; }
.app-item { width: 100%; text-align: left; padding: 11px 10px; background: transparent; color: var(--mh-text-2); border: 1px solid transparent; border-radius: 8px; cursor: pointer; margin-bottom: 4px; }
.app-item:hover { background: var(--mh-hover); }
.app-item[aria-pressed=true] { background: var(--tint); color: var(--mh-accent-text); border-color: color-mix(in srgb, var(--mh-accent) 32%, transparent); }
.app-item:focus-visible { outline: 2px solid var(--mh-accent); outline-offset: -2px; }
.app-name { font-weight: 550; min-width: 0; overflow-wrap: anywhere; }
.app-name small { display: block; font-size: 11px; margin-top: 3px; color: var(--mh-text-3); font-weight: 400; }
.app-count { margin-left: auto; min-width: 24px; padding: 1px 6px; border-radius: 12px; text-align: center; background: var(--mh-border-soft); font-size: 12px; font-variant-numeric: tabular-nums; }
.app-item[aria-pressed=true] .app-count { color: var(--mh-elevated); background: var(--mh-accent); }
.permissions { display: flex; flex-direction: column; height: var(--panel-height); min-width: 0; }
.tools { padding: 12px 14px; gap: 16px; border-bottom: 1px solid var(--mh-border-soft); }
.tools :deep(.ant-checkbox-wrapper) { flex-shrink: 0; white-space: nowrap; }
.role-permissions { flex: 1; min-height: 0; max-height: var(--panel-height); overflow: auto; padding: 9px 12px; overscroll-behavior: contain; }
.role-permissions :deep(.ant-tree) { background: transparent; }
.role-permissions :deep(.ant-tree-treenode) { padding: 4px 0; }
.role-permissions :deep(.ant-tree-node-content-wrapper) { min-width: 0; cursor: default; }
.role-permissions :deep(.ant-tree-indent-unit) { width: 18px; }
.node, .preview-row { display: flex; align-items: center; gap: 3px 9px; flex-wrap: wrap; overflow-wrap: anywhere; }
.kind { flex-shrink: 0; }
.node code, .preview-row code { font-size: 12px; color: var(--mh-text-3); overflow-wrap: anywhere; white-space: normal; }
.origin, .inactive { font-size: 12px; line-height: 20px; border-radius: 4px; padding: 0 6px; }
.origin { background: var(--mh-code-bg); color: var(--mh-text-3); }
.direct { background: color-mix(in srgb, var(--mh-accent) 10%, transparent); color: var(--mh-accent-text); }
.inherited { background: color-mix(in srgb, #6288ff 11%, transparent); color: #375bb8; }
[data-theme='dark'] .inherited { color: #a9c2ff; }
.permissions > .hint { margin: 0; border-top: 1px solid var(--mh-border-soft); padding: 9px 14px; }
.inactive { color: var(--mh-warn); }
.empty { display: grid; justify-items: center; align-content: center; min-height: 160px; color: var(--mh-text-3); }
.role-footer { justify-content: space-between; padding-top: 4px; }
.total { font-size: 13px; color: var(--mh-text-2); }
.total b { color: var(--mh-accent-text); font-size: 15px; }
.actions :deep(.ant-btn + .ant-btn) { margin-inline-start: 0; }
.preview { overflow-wrap: anywhere; }
.preview-heading { justify-content: space-between; flex-wrap: wrap; margin-top: 16px; }
.preview-heading span { color: var(--mh-accent-text); }
.preview .hint { margin: 6px 0 16px; }
.preview-group { margin-top: 12px; border: 1px solid var(--mh-border); border-radius: 9px; overflow: hidden; }
.preview-bar { padding: 8px 14px; background: var(--mh-surface-2); }
.preview-bar :deep(.ant-btn), .origins { margin-inline-start: auto; }
.preview-row { border-top: 1px solid var(--mh-border-soft); padding: 9px 14px; }
.origins { flex-wrap: wrap; }
@media (max-width: 768px) {
  .role-fields { grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) auto; gap: 0 10px; }
  .role-fields > :nth-child(3) { grid-row: 2; grid-column: 1 / -1; }
  .picker { --panel-height: clamp(275px, 47dvh, 460px); display: block; border: 0; }
  .mobile-app { width: 100%; margin-bottom: 10px; }
  .permissions { border: 1px solid var(--mh-border); border-radius: 8px; }
  .role-permissions { padding: 6px 4px; }
  .role-permissions :deep(.ant-tree-indent-unit) { width: 10px; }
  .tools { gap: 8px; padding: 9px; }
  .tools :deep(.ant-checkbox + span) { padding-inline: 5px 0; }
  .node { gap: 3px 6px; }
  .node code { font-size: 11px; }
  .preview-row, .preview-bar { padding: 8px; }
  .preview-bar > span { flex-shrink: 0; }
}
@media (max-width: 560px) {
  .role-footer { flex-direction: column; align-items: stretch; }
  .total { text-align: left; }
  .actions { justify-content: flex-end; }
  .actions :deep(.ant-btn) { padding-inline: 11px; }
  .actions :deep(.ant-btn:first-child) { margin-inline-end: auto; }
}
</style>
