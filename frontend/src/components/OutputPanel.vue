<script setup lang="ts">
import RunOutput from './RunOutput.vue'
import { useRunOutputStore } from '@/stores/runOutput'
const output = useRunOutputStore()
</script>
<template>
  <RunOutput :output="output" />
</template>
