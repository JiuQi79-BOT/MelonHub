<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { PlusOutlined, ReloadOutlined } from '@ant-design/icons-vue'
import { errorText, get, send } from '../api'
import ConstraintSummary from '../components/ConstraintSummary.vue'
import { fields, titles, validate, validId, type Rule } from '../constraintForm'
import { useHub } from '../store'
import PageHead from '../components/PageHead.vue'
import GuardedButton from '../components/GuardedButton.vue'

const path = '/admin/authorization/constraints'
const hub = useHub()
const rows = ref<Rule[]>([]), busy = ref(false), open = ref(false)
const empty = (): Rule => ({ id: 0, scope: 'USER_ROLE', type: 'CARDINALITY', params: { kind: 'GLOBAL', minimum: 0 }, enabled: true })
const form = ref(empty())
const ids = computed(() => fields(form.value.scope, form.value.type))
const entity = computed(() => form.value.scope === 'USER_ROLE' ? '角色' : '权限')
const target = ref<'userId'|'roleId'|'applicationId'>('userId'), id = ref<number>()
const violations = ref<{constraintId:number; message:string}[]>([])
const filtered = ref(false)
const columns = [
  { title: '编号', dataIndex: 'id', width: 76 }, { title: '约束关系', key: 'scope' },
  { title: '类型', key: 'type', width: 92 }, { title: '规则', key: 'rule' },
  { title: '应用', key: 'app' }, { title: '状态', key: 'state' }, { title: '操作', key: 'actions', width: 212 },
]
async function load(inspect = false) {
  if (inspect && !validId(id.value)) return message.warning('请输入正整数 ID')
  busy.value = true
  try {
    const data = inspect
      ? await get<{rules:Rule[]; violations:typeof violations.value}>(path + '/status', { [target.value]: id.value })
      : { rules: await get<Rule[]>(path), violations: [] }
    rows.value = data.rules
    violations.value = data.violations
    filtered.value = inspect
  } catch (e) { message.error(errorText(e)) } finally { busy.value = false }
}
onMounted(() => load())
function edit(rule?: Rule) {
  form.value = rule ? { ...rule, params: { ...rule.params } } : empty()
  open.value = true
}
function resetParams() { form.value.params = { kind: form.value.params.kind || 'GLOBAL' } }
async function change(method: 'POST'|'PUT'|'DELETE', url: string, body?: unknown) {
  busy.value = true
  try {
    await send(method, url, body)
    open.value = false
    message.success('约束已更新')
    await load()
  } catch (e) { message.error(errorText(e)) } finally { busy.value = false }
}
function save() {
  const error = validate(form.value)
  if (error) return message.warning(error)
  const { id, type, scope, params, enabled } = form.value
  return change(id ? 'PUT' : 'POST', id ? path + '/' + id : path,
    { type, scope, params: Object.fromEntries(Object.entries(params).filter(([, v]) => v != null)), enabled })
}
</script>
<template>
  <PageHead title="授权约束" />
  <a-card>
    <a-space wrap class="block-gap">
      <a-select v-model:value="target" style="width:120px" :options="[{value:'userId',label:'全局用户'},{value:'roleId',label:'全局角色'},{value:'applicationId',label:'应用'}]" />
      <a-input-number v-model:value="id" placeholder="对象 ID" :min="1" />
      <a-button :loading="busy" @click="load(true)">查看适用规则</a-button>
      <a-button @click="load()"><ReloadOutlined />全部规则</a-button>
      <GuardedButton fn="domain.configure" type="primary" @click="edit()"><PlusOutlined />新建约束</GuardedButton>
    </a-space>
    <a-alert v-if="filtered" class="block-gap" show-icon :type="violations.length ? 'warning' : 'success'"
      :message="violations.length ? violations.map(v => '#' + v.constraintId + ' ' + v.message).join('，') : '当前已有关系满足全部适用约束'" />
    <a-table row-key="id" :columns="columns" :loading="busy" :data-source="rows" size="small" :scroll="{x:980}">
      <template #bodyCell="{column, record:r}">
        <template v-if="column.key === 'scope'">{{ r.params.kind === 'DOMAIN' ? '隔离域' : '全局' }} · {{ r.scope === 'USER_ROLE' ? '用户与角色' : '角色与权限' }}</template>
        <a-tag v-else-if="column.key === 'type'" color="blue">{{ titles[(r as Rule).type] ?? r.type }}</a-tag>
        <template v-else-if="column.key === 'rule'"><ConstraintSummary :rule="r as Rule" /></template>
        <template v-else-if="column.key === 'app'">{{ r.params.applicationId || '全部应用' }}</template>
        <a-badge v-else-if="column.key === 'state'" :status="r.enabled ? 'success' : 'default'" :text="r.enabled ? '启用' : '停用'"/>
        <a-space v-else-if="column.key === 'actions'">
          <GuardedButton fn="domain.configure" size="small" @click="edit(r as Rule)">编辑</GuardedButton>
          <GuardedButton fn="domain.configure" size="small" @click="change('PUT', path + '/' + r.id + '/enabled', {enabled:!r.enabled})">{{ r.enabled ? '停用' : '启用' }}</GuardedButton>
          <a-popconfirm title="确认删除此约束？" :disabled="!hub.can('domain.configure')" @confirm="change('DELETE', path + '/' + r.id)">
            <GuardedButton fn="domain.configure" danger size="small">删除</GuardedButton>
          </a-popconfirm>
        </a-space>
      </template>
    </a-table>
  </a-card>
  <a-modal v-model:open="open" :title="form.id ? '编辑约束' : '新建约束'" :confirm-loading="busy" @ok="save">
    <a-form layout="vertical">
      <a-form-item label="授权范围"><a-radio-group v-model:value="form.params.kind" :options="[{value:'GLOBAL',label:'全局角色'},{value:'DOMAIN',label:'部门与应用隔离域'}]" /></a-form-item>
      <a-form-item label="约束关系"><a-radio-group v-model:value="form.scope" @change="resetParams" :options="[{value:'USER_ROLE',label:'用户与角色'},{value:'ROLE_PERMISSION',label:'角色与权限'}]" /></a-form-item>
      <a-form-item label="规则"><a-radio-group v-model:value="form.type" @change="resetParams" :options="Object.entries(titles).map(([value,label]) => ({value,label}))" /></a-form-item>
      <a-form-item label="应用范围">
        <a-select v-model:value="form.params.applicationId" allow-clear placeholder="全部应用" :options="hub.applications.map(a => ({value:a.id,label:a.name}))" />
      </a-form-item>
      <a-row :gutter="12">
        <a-col v-for="(key, i) in ids" :key="key" :span="12">
          <a-form-item :label="form.type === 'CARDINALITY' ? ['最小值','最大值'][i] : entity + [' A 的 ID',' B 的 ID'][i]">
            <a-input-number style="width:100%" v-model:value="form.params[key]" :min="form.type === 'CARDINALITY' ? 0 : 1"/>
          </a-form-item>
        </a-col>
      </a-row>
      <a-form-item v-if="form.type === 'CO_OCCURRENCE'">持有 A 时必须同时持有 B。单独持有 B 不受限制。</a-form-item>
      <a-switch v-model:checked="form.enabled" checked-children="启用" un-checked-children="停用" />
    <a-form-item label="规则预览"><ConstraintSummary :rule="form" /></a-form-item>
    </a-form>
  </a-modal>
</template>
