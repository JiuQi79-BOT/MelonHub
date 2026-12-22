<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Modal } from 'ant-design-vue'
import { errorText, get, send } from '../api'
import type { ApplicationPermission } from '../authorization'
import { authorizationPath } from '../authorization'
import GuardedButton from './GuardedButton.vue'

const props = defineProps<{ builtin?: boolean; applicationId: number; permissions: ApplicationPermission[] }>()
const methods = ['GET', 'HEAD', 'POST', 'PUT', 'PATCH', 'DELETE', 'OPTIONS']
interface OperationInput {
  code: string
  name: string
  method: string
  route: string
  enabled: boolean
  authorityCode?: string | null
}
interface Operation extends OperationInput { allRequired?: boolean; id: number; version: number; permissionIds: number[] }
interface PreviewRow { code: string; change: 'CREATE' | 'UPDATE' | 'UNCHANGED' | 'CONFLICT'; issue: string | null }
const changes = { CREATE: '新增', UPDATE: '更新', UNCHANGED: '无变化', CONFLICT: '冲突' }
const empty = (): OperationInput => ({ code: '', name: '', method: 'GET', route: '', enabled: true })

const operations = ref<Operation[]>([])
const error = ref(''), loading = ref(false), saving = ref(false)
const editor = ref(false), importOpen = ref(false), mappingOpen = ref(false)
const draft = ref<OperationInput>(empty()), selected = ref<Operation>(), mapping = ref<number[]>([])
const importText = ref(''), pending = ref<{ version: number; operations: OperationInput[] }>(), preview = ref<PreviewRow[]>([])
const path = computed(() => authorizationPath + '/applications/' + props.applicationId + '/api-catalog')
const options = computed(() => props.permissions.map(permission => ({ value: permission.id, label: permission.name + ' · ' + permission.code })))
const columns = [
  { title: '名称', dataIndex: 'name' }, { title: '标识', dataIndex: 'code' }, { title: '方法', dataIndex: 'method' },
  { title: '路由模板', dataIndex: 'route' }, { title: '后端权限码', key: 'authorityCode' },
  { title: '状态', key: 'status' }, { title: '操作', key: 'actions' },
]
const platformColumns = [
  { title: '方法', dataIndex: 'method', width: 96 }, { title: '路由模板', dataIndex: 'route' },
  { title: '校验菜单或按钮', key: 'checks' },
]
const search = ref('')
const nodes = computed(() => new Map(props.permissions.map(node => [node.id, node])))
const visible = computed(() => {
  const text = search.value.trim().toLowerCase()
  if (!props.builtin || !text) return operations.value
  return operations.value.filter(op => [op.method, op.route, op.name, ...op.permissionIds.map(id => nodes.value.get(id)?.code)]
    .some(value => value?.toLowerCase().includes(text)))
})
let sequence = 0

async function load() {
  const requestId = ++sequence
  operations.value = []
  search.value = ''
  if (!props.applicationId) return
  error.value = ''
  loading.value = true
  try {
    const result = await get<Operation[]>(path.value)
    if (requestId === sequence) operations.value = result
  } catch (exception) {
    if (requestId === sequence) error.value = errorText(exception)
  } finally {
    if (requestId === sequence) loading.value = false
  }
}
watch(() => props.applicationId, () => {
  editor.value = false
  importOpen.value = false
  mappingOpen.value = false
  void load()
}, { immediate: true })
watch(importText, () => { pending.value = undefined; preview.value = [] })

function edit(item?: Operation) {
  selected.value = item
  draft.value = item ? { code: item.code, name: item.name, method: item.method, route: item.route,
    enabled: item.enabled, authorityCode: item.authorityCode } : empty()
  editor.value = true
}

async function run(task: () => Promise<void>) {
  error.value = ''
  saving.value = true
  try { await task() } catch (exception) { error.value = errorText(exception) } finally { saving.value = false }
}

const save = () => run(async () => {
  const item = selected.value
  const operation = { ...draft.value, authorityCode: draft.value.authorityCode?.trim() || null }
  await send(item ? 'PUT' : 'POST', item ? path.value + '/' + item.id : path.value, operation)
  editor.value = false
  await load()
})

function openMapping(item: Operation) {
  selected.value = item
  mapping.value = [...item.permissionIds]
  mappingOpen.value = true
}

const saveMapping = () => run(async () => {
  const item = selected.value
  if (!item) return
  await send('PUT', path.value + '/' + item.id + '/permissions', { permissionIds: mapping.value })
  mappingOpen.value = false
  await load()
})

function remove(item: Operation) {
  const target = path.value + '/' + item.id
  Modal.confirm({ title: '删除 API', content: item.name, onOk: () => run(async () => { await send('DELETE', target); await load() }) })
}

const previewImport = () => run(async () => {
  pending.value = undefined
  preview.value = []
  const body = JSON.parse(importText.value) as { version: number; operations: OperationInput[] }
  preview.value = await send<PreviewRow[]>('POST', path.value + '/preview', body)
  pending.value = body
})

const applyImport = () => run(async () => {
  if (!pending.value) return
  await send('POST', path.value + '/import', pending.value)
  importOpen.value = false
  await load()
})
</script>

<template>
  <a-alert v-if="error" :message="error" type="error" show-icon class="catalog-error" />
  <template v-if="builtin">
    <a-alert type="info" class="catalog-actions" show-icon message="平台接口沿用菜单和按钮权限"
             description="目录由后端生成，实际操作还会校验管理范围、目标对象和委派权限。可在全局角色中调整授权。" />
    <a-input-search v-model:value="search" class="catalog-actions" allow-clear placeholder="搜索方法、路由、权限名称或编码" />
  </template>
  <a-space v-else wrap class="catalog-actions">
    <GuardedButton fn="authorization.configure" :app="applicationId" :disabled="!applicationId" type="primary" @click="edit()">登记 API</GuardedButton>
    <GuardedButton fn="authorization.configure" :app="applicationId" :disabled="!applicationId" @click="importOpen = true">增量导入</GuardedButton>
  </a-space>
  <a-table :columns="builtin ? platformColumns : columns" :data-source="visible" :loading="loading" size="small" row-key="id">
    <template #bodyCell="{ column, record }">
      <template v-if="column.key === 'checks'">
        <a-tag v-if="record.permissionIds.length > 1" color="blue">{{ record.allRequired ? '同时满足' : '任一满足' }}</a-tag>
        <div v-for="id in record.permissionIds" :key="id">
          {{ nodes.get(id)?.name }} <code>{{ nodes.get(id)?.code }}</code>
        </div>
      </template>
      <template v-if="column.key === 'authorityCode'">{{ record.authorityCode ?? record.code }}</template>
      <template v-if="column.key === 'status'"><a-tag :color="record.enabled ? 'green' : undefined">{{ record.enabled ? '启用' : '停用' }}</a-tag></template>
      <template v-if="column.key === 'actions'">
        <a-space wrap>
          <GuardedButton fn="authorization.configure" :app="applicationId" size="small" @click="edit(record as Operation)">编辑</GuardedButton>
          <GuardedButton fn="authorization.configure" :app="applicationId" size="small" @click="openMapping(record as Operation)">权限映射</GuardedButton>
          <GuardedButton fn="authorization.configure" :app="applicationId" size="small" danger @click="remove(record as Operation)">删除</GuardedButton>
        </a-space>
      </template>
    </template>
  </a-table>
  <a-modal v-model:open="editor" :title="selected ? '编辑 API' : '登记 API'" :confirm-loading="saving"
           :ok-button-props="{ disabled: !draft.code || !draft.name || !draft.route }" @ok="save">
    <a-alert v-if="error" :message="error" type="error" show-icon />
    <a-form layout="vertical">
      <a-form-item label="稳定标识" required><a-input v-model:value="draft.code" :disabled="!!selected" :maxlength="100" /></a-form-item>
      <a-form-item label="名称" required><a-input v-model:value="draft.name" :maxlength="100" /></a-form-item>
      <a-form-item label="HTTP 方法"><a-select v-model:value="draft.method" :options="methods.map(value => ({ value }))" /></a-form-item>
      <a-form-item label="路由模板" required><a-input v-model:value="draft.route" placeholder="/orders/{id}" :maxlength="500" /></a-form-item>
      <a-form-item label="后端权限码"><a-input v-model:value="draft.authorityCode" aria-label="后端权限码"
                                           placeholder="默认使用稳定标识" :maxlength="100" /></a-form-item>
      <a-form-item label="启用"><a-switch v-model:checked="draft.enabled" /></a-form-item>
    </a-form>
  </a-modal>
  <a-modal v-model:open="mappingOpen" title="API 权限映射" :confirm-loading="saving" @ok="saveMapping">
    <a-alert v-if="error" :message="error" type="error" show-icon />
    <a-form layout="vertical"><a-form-item label="满足任一所选权限即可通过">
      <a-select v-model:value="mapping" mode="multiple" show-search option-filter-prop="label" :options="options" />
    </a-form-item></a-form>
  </a-modal>
  <a-modal v-model:open="importOpen" title="增量导入 API" :footer="null">
    <a-alert v-if="error" :message="error" type="error" show-icon />
    <a-form layout="vertical">
      <a-form-item label="版本 1 JSON"><a-textarea v-model:value="importText" :rows="7" placeholder='{"version":1,"operations":[...]}' /></a-form-item>
    </a-form>
    <a-table v-if="preview.length" :data-source="preview" :pagination="false" size="small"
             :columns="[{ title: '标识', dataIndex: 'code' }, { title: '变更', key: 'change' }, { title: '原因', dataIndex: 'issue' }]">
      <template #bodyCell="{ column, record }"><template v-if="column.key === 'change'">{{ changes[(record as PreviewRow).change] }}</template></template>
    </a-table>
    <template v-if="builtin">
    <a-alert type="info" class="catalog-actions" show-icon message="平台接口沿用菜单和按钮权限"
             description="目录由后端生成，实际操作还会校验管理范围、目标对象和委派权限。可在全局角色中调整授权。" />
    <a-input-search v-model:value="search" class="catalog-actions" allow-clear placeholder="搜索方法、路由、权限名称或编码" />
  </template>
  <a-space v-else wrap class="catalog-actions">
      <GuardedButton fn="authorization.configure" :app="applicationId" :disabled="!importText.trim()" :loading="saving" @click="previewImport">预览</GuardedButton>
      <GuardedButton fn="authorization.configure" :app="applicationId" :disabled="!pending || preview.some(row => row.change === 'CONFLICT')"
                     :loading="saving" type="primary" @click="applyImport">确认导入</GuardedButton>
    </a-space>
  </a-modal>
</template>

<style scoped>
.catalog-actions, .catalog-error { margin-bottom: 12px; }
</style>
