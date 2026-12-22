<script setup lang="ts">
import { summary, validate, type Rule } from '../constraintForm'
defineProps<{ rule: Rule }>()
</script>

<template>
  <span v-if="validate(rule)" role="alert">{{ validate(rule) }}</span>
  <span v-else>{{ summary(rule) }}</span>
</template>
