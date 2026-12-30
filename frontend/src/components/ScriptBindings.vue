<script setup lang="ts">
import ExpectedBindingsEditor from './ExpectedBindingsEditor.vue'
import { useProjectFileStore } from '@/stores/projectFiles'
const props = defineProps<{ documentId: string }>()
const files = useProjectFileStore()
</script>
<template>
  <ExpectedBindingsEditor
    :document-id="props.documentId"
    :model-value="files.expectedBindings(props.documentId)"
    @update:model-value="files.setExpectedBindings(props.documentId, $event)"
  />
</template>
