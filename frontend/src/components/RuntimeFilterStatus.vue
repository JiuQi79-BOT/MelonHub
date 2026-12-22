<script setup lang="ts">
import { runtimeError, type RuntimeFilters } from '../runtimeFilter'
defineProps<{ filters: RuntimeFilters; available: boolean; busy: boolean }>()
</script>

<template>
  <p v-if="runtimeError(filters)" role="alert">{{ runtimeError(filters) }}</p>
  <p v-else-if="!available && !busy" role="status">独立日志库未启用或暂时不可用，业务审计日志仍可正常使用。</p>
</template>

<style scoped>
p { margin: 12px 0; color: #6e5207; }
[role=alert] { color: #b42318; }
</style>
