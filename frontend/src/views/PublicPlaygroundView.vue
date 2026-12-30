<script setup lang="ts">
import { computed, ref, onBeforeUnmount, onMounted } from 'vue'
import { onBeforeRouteLeave } from 'vue-router'
import { t } from '@/i18n'
import ScriptWorkspace from '@/components/playground/ScriptWorkspace.vue'
import { blankDraft, copyDraft } from '@/playground/scriptDraft'
import { examples } from '@/playground/examples'
import { useAuthStore } from '@/stores/auth'
import peelLogo from '@/assets/peel-logo.png'

const auth = useAuthStore()
const selected = ref('simple')
const epoch = ref(0)
function exampleDraft(id: string) {
  const example = examples.find((item) => item.id === id)
  return example ? copyDraft({ name: t(example.label), ...example.draft }) : blankDraft()
}
const draft = ref(exampleDraft(selected.value))
const baseline = ref(JSON.stringify(draft.value))
const dirty = computed(() => JSON.stringify(draft.value) !== baseline.value)
function discardAllowed() {
  return !dirty.value || window.confirm(t('playgroundDiscardChanges'))
}
function choose(id: string) {
  if (!discardAllowed()) return
  selected.value = id
  draft.value = exampleDraft(id)
  baseline.value = JSON.stringify(draft.value)
  epoch.value++
}
function unload(event: BeforeUnloadEvent) {
  if (dirty.value) {
    event.preventDefault()
    event.returnValue = ''
  }
}
onBeforeRouteLeave(discardAllowed)
onMounted(() => window.addEventListener('beforeunload', unload))
onBeforeUnmount(() => window.removeEventListener('beforeunload', unload))
</script>
<template>
  <main class="public-playground">
    <header>
      <img :src="peelLogo" alt="" width="42" height="36" />
      <h1>{{ t('publicPlayground') }}</h1>
      <a
        :href="auth.isAuthenticated ? '/me/playground' : '/login?redirect=/me/playground'"
        target="_blank"
        rel="noopener"
      >
        {{ auth.isAuthenticated ? t('personalPlayground') : t('playgroundSignInToSave') }}
      </a>
    </header>
    <p class="notice">{{ t('playgroundPublicNotice') }}</p>
    <div class="examples">
      <label for="public-example">{{ t('playgroundExamples') }}</label>
      <select
        id="public-example"
        :value="selected"
        @change="
          (event) => {
            const element = event.target as HTMLSelectElement
            choose(element.value)
            element.value = selected
          }
        "
      >
        <option value="blank">{{ t('playgroundBlank') }}</option>
        <option v-for="example in examples" :key="example.id" :value="example.id">
          {{ t(example.label) }}
        </option>
      </select>
      <button type="button" @click="choose(selected)">{{ t('playgroundReset') }}</button>
    </div>
    <ScriptWorkspace
      :key="epoch"
      mode="public"
      :name="draft.name"
      v-model:source="draft.source"
      v-model:expected-bindings="draft.expectedBindings"
      v-model:bindings-json="draft.bindingsJson"
    />
  </main>
</template>
<style scoped>
.public-playground {
  padding: 18px 22px;
  background: var(--peel-background);
  color: var(--peel-text);
  min-height: 100dvh;
  display: flex;
  flex-direction: column;
  gap: 12px;
  box-sizing: border-box;
}
header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  padding-right: 100px;
}
h1 {
  margin: 0;
  font-size: 22px;
}
header a {
  margin-left: auto;
  color: var(--peel-accent);
}
.notice {
  margin: 0;
  color: var(--peel-muted);
  font-size: 13px;
  line-height: 1.5;
}
.examples {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}
select,
button {
  background: var(--peel-surface);
  border: 1px solid var(--peel-border);
  padding: 7px 10px;
  color: var(--peel-text);
  border-radius: 6px;
  cursor: pointer;
}
</style>
