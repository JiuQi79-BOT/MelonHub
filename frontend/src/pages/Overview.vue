<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRightOutlined, ReloadOutlined } from '@ant-design/icons-vue'
import { useHub } from '../store'
import { get, errorText } from '../api'
import type { SystemStatus } from '../types'
import PageHead from '../components/PageHead.vue'

const hub = useHub(), router = useRouter()
const status = ref<SystemStatus>(), error = ref(''), busy = ref(false)
const globalAccess = computed(() => hub.me?.allApplications && hub.me.allDepartments && hub.can('authorization.view'))
const appAccess = computed(() => hub.me?.allDepartments && hub.can('authorization.view'))
const metrics = computed(() => [
  ['启用用户', status.value?.counts?.enabledUsers],
  ['全局角色', status.value?.counts?.roles],
  ['应用权限', status.value?.counts?.permissions],
  ['有效分配', status.value?.counts?.assignments],
])
const links = computed(() => [
  { title: '全局角色', text: '组合跨应用权限，设置角色继承关系。', path: '/authorization', tab: 'roles', visible: globalAccess.value },
  { title: '用户授权', text: '分配角色、设置到期时间和发起复核。', path: '/authorization', tab: 'grants', visible: globalAccess.value && hub.can('org.view') },
  { title: '应用权限', text: '维护应用的登录、菜单、页面和按钮。', path: '/authorization', tab: 'permissions', visible: appAccess.value },
  { title: 'RBAC2 约束', text: '检查基数、互斥和共现规则。', path: '/constraints', visible: globalAccess.value },
  { title: '部门与成员', text: '维护组织归属，查看可管理的成员。', path: '/departments', visible: hub.me?.allApplications && hub.can('org.view') },
  { title: '申请与复核', text: '查看授权申请，处理权限复核。', path: '/authorization', tab: 'governance', visible: hub.me?.allDepartments && hub.can('governance.view') },
  { title: '接入指南', text: '对接统一登录，查询用户权限。', path: '/integration', visible: true },
].filter(link => link.visible))
async function load() {
  busy.value = true
  error.value = ''
  try {
    await hub.refreshHealth()
    if (hub.can('system.view')) status.value = await get<SystemStatus>('/admin/system/status')
  } catch (e) { status.value = undefined; error.value = errorText(e) }
  finally { busy.value = false }
}
onMounted(load)
</script>

<template>
  <PageHead title="权限概览" description="全局角色决定用户能做什么，部门限定组织关系和数据范围。">
    <a-button :loading="busy" @click="load"><ReloadOutlined />刷新</a-button>
  </PageHead>
  <a-alert v-if="hub.me?.role === 'UNASSIGNED'" type="info" show-icon class="block-gap"
           message="尚未设置平台管理范围" description="请联系有委派权限的管理员，在全局授权的用户角色中设置平台管理范围。" />
  <a-alert v-if="error" type="warning" :message="error" show-icon class="block-gap" />
  <div v-if="status?.counts" class="metrics">
    <a-card v-for="[label, value] in metrics" :key="String(label)" size="small">
      <a-statistic :title="String(label)" :value="value ?? '—'" />
    </a-card>
  </div>
  <a-card v-if="status && globalAccess && hub.can('governance.view')" class="block-gap" size="small">
    <a-space wrap>
      <a-badge status="processing" />待审批 {{ status.pendingRequests ?? '—' }}
      <a-divider type="vertical" />待复核 {{ status.openReviews ?? '—' }}
      <a-divider type="vertical" />七天内到期 {{ status.expiringIn7Days ?? '—' }}
      <router-link to="/authorization?tab=governance">处理审批与复核 <ArrowRightOutlined /></router-link>
    </a-space>
  </a-card>
  <div class="shortcuts">
    <a-card v-for="link in links" :key="link.title" hoverable @click="router.push({path:link.path, query:{tab:link.tab}})">
      <router-link :to="{path:link.path, query:{tab:link.tab}}" @click.stop>{{ link.title }} <ArrowRightOutlined /></router-link>
      <p class="muted">{{ link.text }}</p>
    </a-card>
  </div>
</template>

<style scoped>
.metrics, .shortcuts { display: grid; gap: 16px; margin-bottom: 18px; grid-template-columns: repeat(4, minmax(0, 1fr)); }
.shortcuts { grid-template-columns: repeat(auto-fit, minmax(min(265px, 100%), 1fr)); }
.shortcuts a { display: flex; justify-content: space-between; align-items: center; font-weight: 600; font-size: 16px; }
.shortcuts p { margin: 12px 0 0; }
@media (max-width: 780px) { .metrics { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
</style>
