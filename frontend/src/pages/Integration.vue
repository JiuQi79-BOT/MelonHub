<script setup lang="ts">
import { computed, ref } from 'vue'
import { useHub } from '../store'
import PageHead from '../components/PageHead.vue'
const hub = useHub()
const selected = ref<number>(hub.applications[0]?.id)
const application = computed(() => hub.applications.find(item => item.id === selected.value)?.code ?? 'course-project-management')
const body = computed(() => JSON.stringify({ username: '<用户名>', password: '<用户密码>', systems: [application.value] }, null, 2))
const endpoints = [
  ['POST', '/auth/login', '用账号和密码登录，按 systems 申请应用访问权。'],
  ['GET', '/auth/me', '获取当前用户身份。'],
  ['GET', '/auth/permissions/{permission}', '查询页面或按钮权限。'],
  ['GET', '/auth/api-permissions/{operationId}', '由业务后端查询 API 权限。'],
  ['GET', '/auth/api-permissions', '读取 API 权限。'],
  ['GET', '/auth/departments/{departmentId}/users', '在允许的数据范围内查找部门成员。'],
  ['POST', '/auth/logout', '结束当前会话。'],
]
</script>

<template>
  <PageHead title="接入指南" description="先配置应用权限树和 API 映射，再把所需权限加入全局角色并分配给用户。" />
  <a-card title="统一登录" class="block-gap">
    <template #extra>
      <a-select v-if="hub.applicationOptions.length" v-model:value="selected" :options="hub.applicationOptions" style="width:min(180px, 40vw)" />
    </template>
    <p>通过 HTTPS 发送 JSON。下方示例仅显示占位符。</p>
    <pre>POST /auth/login
Content-Type: application/json

{{ body }}</pre>
    <p>后续请求使用登录返回的 accessToken。指定应用时，应用编码必须包含在该令牌允许访问的应用中。</p>
    <pre>Authorization: Bearer &lt;accessToken&gt;
X-MelonHub-Application: {{ application }}</pre>
    <a-alert type="info" show-icon message="业务后端须检查 allowed 字段。网络出错或返回拒绝时停止操作。API Key 仅保存在服务端。" />
  </a-card>
  <a-card title="常用接口">
    <a-list :data-source="endpoints">
      <template #renderItem="{ item }"><a-list-item><a-space wrap>
        <a-tag color="blue">{{ item[0] }}</a-tag><code>{{ item[1] }}</code><span class="muted">{{ item[2] }}</span>
      </a-space></a-list-item></template>
    </a-list>
    <p>更改部门不会重新分配角色。若应用需要限制可见数据，服务端还应校验组织归属和已授权的数据范围。</p>
  </a-card>
</template>
<style scoped>
pre { padding: 16px; overflow: auto; background: var(--mh-bg, #7979790c); border: 1px solid var(--mh-border); border-radius: 8px; }
code { overflow-wrap: anywhere; }
</style>
