<script setup lang="ts">
import { ref, watch } from 'vue'
import { get, errorText } from '../api'
import { authorizationPath, permissionKinds, type ApplicationPermission } from '../authorization'
import { useHub } from '../store'
interface Access { loginAllowed: boolean; direct: ApplicationPermission[]; inherited: ApplicationPermission[] }
const props = defineProps<{ open: boolean; userId?: number }>()
const emit = defineEmits<{ 'update:open': [value: boolean] }>()
const hub = useHub()
const app = ref<number>(), data = ref<Access>(), error = ref(''), busy = ref(false)
watch(() => props.open, open => {
  if (open && !hub.applications.some(a => a.id === app.value)) app.value = hub.applications[0]?.id
})
watch([() => props.open, () => props.userId, app], async ([open, user, id], _, invalidate) => {
  data.value = undefined
  error.value = ''
  busy.value = false
  if (!open || !user || !id) return
  let active = true
  invalidate(() => { active = false })
  busy.value = true
  try {
    const result = await get<Access>(authorizationPath + '/users/' + user + '/applications/' + id + '/permissions')
    if (active) data.value = result
  } catch (e) {
    if (active) error.value = errorText(e)
  } finally {
    if (active) busy.value = false
  }
}, { immediate: true })
</script>

<template>
  <a-drawer :open="open" title="用户的有效权限" width="min(100vw, 540px)" @close="emit('update:open', false)">
    <a-select v-model:value="app" placeholder="选择应用" :options="hub.applicationOptions" style="width:100%" />
    <a-spin :spinning="busy">
      <a-alert v-if="error" type="error" :message="error" show-icon class="block-gap" />
      <template v-if="data">
        <a-alert :type="data.loginAllowed ? 'success' : 'warning'" show-icon class="block-gap"
          :message="data.loginAllowed ? '允许登录此应用' : '没有此应用的有效登录权限'" />
        <section v-for="group in [{ title: '直接权限', rows: data.direct }, { title: '继承权限', rows: data.inherited }]" :key="group.title">
          <h3>{{ group.title }} · {{ group.rows.length }}</h3>
          <a-list size="small" :data-source="group.rows" :locale="{ emptyText: '暂无权限' }">
            <template #renderItem="{ item }">
              <a-list-item><a-space wrap><a-tag>{{ permissionKinds[(item as ApplicationPermission).kind] }}</a-tag>
                {{ item.name }} <code>{{ item.code }}</code></a-space></a-list-item>
            </template>
          </a-list>
        </section>
      </template>
    </a-spin>
  </a-drawer>
</template>
<style scoped>
section { margin-top: 24px; }
code { overflow-wrap: anywhere; }
</style>
