<script setup lang="ts">
import { computed } from 'vue'
import BindingsEditor from './BindingsEditor.vue'
import { useRunBindingsStore } from '@/stores/runBindings'
import { useWorkspaceSelectionStore } from '@/stores/workspaceSelection'
import { useProjectFileStore } from '@/stores/projectFiles'
const bindingsStore = useRunBindingsStore()
const selection = useWorkspaceSelectionStore()
const files = useProjectFileStore()
const expectedNames = computed(() =>
  selection.activeScriptId
    ? files.expectedBindings(selection.activeScriptId).flatMap((binding) => binding.name ? [binding.name] : [])
    : [],
)
</script>
<template>
  <BindingsEditor :bindings-store="bindingsStore" :expected-names="expectedNames" />
</template>
