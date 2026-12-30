<script setup lang="ts">
import { onMounted, onBeforeUnmount, ref } from 'vue'
import { t } from '@/i18n'

const emit = defineEmits<{ choice: [choice: 'save' | 'discard' | 'cancel'] }>()
const dialog = ref<HTMLDialogElement>()
const cancel = ref<HTMLButtonElement>()
let previousFocus: HTMLElement | null = null
onMounted(() => {
  previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null
  dialog.value?.showModal()
  cancel.value?.focus()
})
onBeforeUnmount(() => {
  dialog.value?.close()
  if (previousFocus?.isConnected) previousFocus.focus()
})
</script>
<template>
  <dialog
    ref="dialog"
    role="dialog"
    aria-modal="true"
    aria-labelledby="personal-unsaved"
    @cancel.prevent="emit('choice', 'cancel')"
  >
    <h2 id="personal-unsaved">{{ t('unsavedChanges') }}</h2>
    <p>{{ t('playgroundDiscardChanges') }}</p>
    <div>
      <button type="button" class="primary" @click="emit('choice', 'save')">{{ t('save') }}</button>
      <button type="button" @click="emit('choice', 'discard')">{{ t('playgroundDiscard') }}</button>
      <button ref="cancel" type="button" @click="emit('choice', 'cancel')">
        {{ t('cancel') }}
      </button>
    </div>
  </dialog>
</template>
<style scoped>
dialog {
  padding: 24px;
  margin: auto;
  max-width: calc(100vw - 24px);
  color: var(--peel-text);
  border: 1px solid var(--peel-border);
  border-radius: 12px;
  background: var(--peel-surface);
}
dialog::backdrop {
  background: #000a;
}
button {
  border: 1px solid var(--peel-border);
  border-radius: 6px;
  background: var(--peel-raised);
  color: var(--peel-text);
  padding: 7px 12px;
  margin-right: 6px;
  cursor: pointer;
}
.primary {
  background: var(--peel-accent);
  color: #141414;
}
button:focus-visible {
  outline: 2px solid var(--peel-accent);
  outline-offset: 2px;
}
</style>
