<script setup lang="ts">
defineProps<{ name: string; telephone: string }>()
</script>

<template>
  <dl class="user-contact">
    <dt>姓名</dt><dd>{{ name }}</dd>
    <dt>电话号码</dt><dd>{{ telephone || '未登记' }}</dd>
  </dl>
</template>

<style scoped>
.user-contact { display: grid; grid-template-columns: 7em 1fr; gap: 12px; margin: 24px 0 8px; }
dt { color: #667085; }
dd { margin: 0; overflow-wrap: anywhere; }
</style>
