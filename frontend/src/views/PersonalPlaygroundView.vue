<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { t } from '@/i18n'
import { useAuthStore } from '@/stores/auth'
import { PersonalScriptError, usePersonalScriptsStore } from '@/stores/personalScripts'
import { blankDraft, copyDraft, examples } from '@/playground/examples'
import ScriptWorkspace from '@/components/playground/ScriptWorkspace.vue'

const scripts = usePersonalScriptsStore()
const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const loading = ref(false)
const deleting = ref(false)
const error = ref('')
const conflict = ref(false)
const epoch = ref(0)
const prompt = ref(false)
let resolvePrompt: ((choice: 'save' | 'discard' | 'cancel') => void) | undefined
let generation = 0
let skipGuard = false

function showError(caught: unknown) {
  if (caught instanceof DOMException && caught.name === 'AbortError') return
  conflict.value =
    caught instanceof PersonalScriptError &&
    (caught.code === 'file_version_conflict' || caught.status === 404)
  error.value = caught instanceof Error ? caught.message : t('theRequestFailedPleaseTryAgain')
}
async function loadRoute(id: string | undefined) {
  if (!auth.isAuthenticated || skipGuard) return
  if (id && scripts.activeId === id && scripts.draft) return
  const started = ++generation
  scripts.clearDraft()
  loading.value = true
  error.value = ''
  conflict.value = false
  try {
    if (id) await scripts.open(id)
    if (started === generation) epoch.value++
  } catch (caught) {
    if (started === generation) showError(caught)
  } finally {
    if (started === generation) {
      try {
        await scripts.list()
      } catch (caught) {
        if (started === generation && !error.value) showError(caught)
      } finally {
        if (started === generation) loading.value = false
      }
    }
  }
}
watch(
  () => route.params.scriptId,
  (id) => {
    if (route.name === 'personal-playground')
      void loadRoute(typeof id === 'string' ? id : undefined)
  },
  { immediate: true },
)

async function persist(navigate = true): Promise<boolean> {
  if (!scripts.draft || scripts.saving || deleting.value || !auth.isAuthenticated) return false
  if (!scripts.draft.name.trim()) {
    error.value = t('playgroundNameRequired')
    return false
  }
  error.value = ''
  conflict.value = false
  try {
    const saved = await scripts.save()
    if (!saved) return false
    if (navigate && route.params.scriptId !== saved.id) {
      await router.replace({ name: 'personal-playground', params: { scriptId: saved.id } })
    }
    return !scripts.dirty
  } catch (caught) {
    showError(caught)
    return false
  }
}
function finishPrompt(choice: 'save' | 'discard' | 'cancel') {
  prompt.value = false
  resolvePrompt?.(choice)
  resolvePrompt = undefined
}
async function mayLeave() {
  if (skipGuard) return true
  if (scripts.saving || deleting.value) return false
  if (!scripts.dirty) return true
  if (resolvePrompt) return false
  prompt.value = true
  const choice = await new Promise<'save' | 'discard' | 'cancel'>((resolve) => {
    resolvePrompt = resolve
  })
  if (choice === 'cancel') return false
  if (choice === 'save') return persist(false)
  return true
}
onBeforeRouteLeave(mayLeave)
onBeforeRouteUpdate((to) => {
  if (to.params.scriptId === scripts.activeId && scripts.draft) return true
  return mayLeave()
})
async function startNew(next = blankDraft(), alreadyConfirmed = false) {
  if (!alreadyConfirmed && !(await mayLeave())) return
  skipGuard = true
  try {
    if (route.params.scriptId)
      await router.replace({ name: 'personal-playground', params: { scriptId: '' } })
  } finally {
    skipGuard = false
  }
  ++generation
  loading.value = false
  scripts.start(next)
  epoch.value++
  error.value = ''
  conflict.value = false
}
async function chooseExample(event: Event) {
  const select = event.target as HTMLSelectElement
  const example = examples.find((item) => item.id === select.value)
  select.value = ''
  if (example) await startNew(copyDraft({ name: t(example.label), ...example.draft }))
}
async function reload() {
  if (scripts.saving || deleting.value) return
  if (scripts.dirty && !window.confirm(t('playgroundDiscardChanges'))) return
  const id = scripts.activeId
  if (id) {
    const started = ++generation
    loading.value = true
    try {
      await scripts.open(id)
      if (started === generation) {
        error.value = ''
        conflict.value = false
        epoch.value++
      }
    } catch (caught) {
      if (started === generation) showError(caught)
    } finally {
      if (started === generation) loading.value = false
    }
  } else {
    scripts.reset()
    epoch.value++
  }
}
async function copyConflict() {
  if (!scripts.draft) return
  const copy = copyDraft(scripts.draft)
  copy.name = t('playgroundCopyName', { name: copy.name.slice(0, 100) })
  await startNew(copy, true)
  await persist()
}
async function remove() {
  if (!scripts.baseline || scripts.saving || deleting.value) return
  if (!window.confirm(t('playgroundDeleteConfirm', { name: scripts.baseline.name }))) return
  deleting.value = true
  error.value = ''
  conflict.value = false
  try {
    await scripts.remove()
    skipGuard = true
    await router.replace({ name: 'personal-playground', params: { scriptId: '' } })
    await scripts.list()
  } catch (caught) {
    showError(caught)
  } finally {
    deleting.value = false
    skipGuard = false
  }
}
function unload(event: BeforeUnloadEvent) {
  if (scripts.dirty || scripts.saving) {
    event.preventDefault()
    event.returnValue = ''
  }
}
function saveShortcut(event: KeyboardEvent) {
  if (
    (event.ctrlKey || event.metaKey) &&
    !event.altKey &&
    !event.isComposing &&
    event.key.toLowerCase() === 's'
  ) {
    event.preventDefault()
    event.stopPropagation()
    if (!prompt.value) void persist()
  }
}
onMounted(() => window.addEventListener('beforeunload', unload))
onBeforeUnmount(() => {
  ++generation
  finishPrompt('cancel')
  window.removeEventListener('beforeunload', unload)
  scripts.clear()
})
</script>
<template>
  <main class="personal-playground" @keydown.capture="saveShortcut">
    <header>
      <h1>{{ t('personalPlayground') }}</h1>
      <RouterLink to="/playground" target="_blank" rel="noopener">{{
        t('publicPlayground')
      }}</RouterLink>
    </header>
    <p class="notice">{{ t('playgroundPersonalNotice') }}</p>
    <div class="personal-layout">
      <aside class="script-list">
        <h2>{{ t('playgroundMyScripts') }}</h2>
        <button
          type="button"
          class="primary"
          :disabled="loading || deleting || scripts.saving"
          @click="startNew()"
        >
          {{ t('playgroundNewScript') }}
        </button>
        <label for="personal-example">{{ t('playgroundExamples') }}</label>
        <select
          id="personal-example"
          :disabled="loading || deleting || scripts.saving"
          @change="chooseExample"
        >
          <option value="">{{ t('playgroundChooseExample') }}</option>
          <option v-for="example in examples" :key="example.id" :value="example.id">
            {{ t(example.label) }}
          </option>
        </select>
        <p v-if="!scripts.items.length && !loading" class="notice">{{ t('playgroundEmpty') }}</p>
        <nav :aria-label="t('playgroundMyScripts')">
          <RouterLink
            v-for="item in scripts.items"
            :key="item.id"
            :to="{ name: 'personal-playground', params: { scriptId: item.id } }"
            :aria-current="scripts.activeId === item.id ? 'page' : undefined"
            >{{ item.name }}</RouterLink
          >
        </nav>
      </aside>
      <div class="personal-content">
        <p v-if="loading" role="status">{{ t('playgroundLoading') }}</p>
        <div v-if="error" class="error" role="alert">
          {{ error }}
          <template v-if="conflict && scripts.draft">
            <p>{{ t('playgroundConflict') }}</p>
            <button type="button" @click="copyConflict">{{ t('playgroundSaveCopy') }}</button>
            <button type="button" @click="reload">{{ t('playgroundLoadServer') }}</button>
          </template>
          <button
            v-else-if="!scripts.draft"
            type="button"
            @click="
              loadRoute(
                typeof route.params.scriptId === 'string' ? route.params.scriptId : undefined,
              )
            "
          >
            {{ t('tryAgain') }}
          </button>
        </div>
        <template v-if="scripts.draft && !loading">
          <div class="metadata">
            <label for="script-name">{{ t('name') }}</label>
            <input
              id="script-name"
              v-model="scripts.draft.name"
              maxlength="120"
              :placeholder="t('playgroundScriptName')"
              :disabled="deleting"
            />
            <span class="notice" role="status">{{
              scripts.saving
                ? t('saving')
                : scripts.dirty || !scripts.activeId
                  ? t('unsavedChanges')
                  : t('saved')
            }}</span>
          </div>
          <ScriptWorkspace
            :key="epoch"
            mode="personal"
            :name="scripts.draft.name"
            v-model:source="scripts.draft.source"
            v-model:expected-bindings="scripts.draft.expectedBindings"
            v-model:bindings-json="scripts.draft.bindingsJson"
            :disabled="deleting || auth.sessionExpired"
            @save="persist()"
          >
            <template #actions>
              <button
                type="button"
                class="primary"
                :disabled="scripts.saving || deleting"
                @click="persist()"
              >
                {{ t('save') }} <small>Ctrl+S</small>
              </button>
              <button type="button" :disabled="scripts.saving || deleting" @click="reload">
                {{ t('playgroundReset') }}
              </button>
              <button
                v-if="scripts.activeId"
                type="button"
                :disabled="scripts.saving || deleting"
                @click="remove"
              >
                {{ t('delete') }}
              </button>
            </template>
          </ScriptWorkspace>
        </template>
        <div v-else-if="!loading && !error" class="welcome">
          <h2>{{ t('playgroundWelcomeTitle') }}</h2>
          <p>{{ t('playgroundWelcome') }}</p>
          <button type="button" class="primary" @click="startNew()">
            {{ t('playgroundNewScript') }}
          </button>
        </div>
      </div>
    </div>
    <div v-if="prompt" class="dialog-backdrop">
      <section role="dialog" aria-modal="true" aria-labelledby="personal-unsaved" class="dialog">
        <h2 id="personal-unsaved">{{ t('unsavedChanges') }}</h2>
        <p>{{ t('playgroundDiscardChanges') }}</p>
        <div>
          <button type="button" class="primary" @click="finishPrompt('save')">
            {{ t('save') }}
          </button>
          <button type="button" @click="finishPrompt('discard')">
            {{ t('playgroundDiscard') }}
          </button>
          <button type="button" @click="finishPrompt('cancel')">{{ t('cancel') }}</button>
        </div>
      </section>
    </div>
  </main>
</template>
<style scoped>
.personal-playground {
  padding: 18px 22px;
  background: var(--peel-background);
  color: var(--peel-text);
  min-height: calc(100dvh - var(--app-header-height));
  display: flex;
  flex-direction: column;
  gap: 12px;
  box-sizing: border-box;
}
header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
h1 {
  margin: 0;
  font-size: 22px;
}
header a {
  color: var(--peel-accent);
}
.notice {
  margin: 0;
  color: var(--peel-muted);
  font-size: 13px;
  line-height: 1.5;
}
.personal-layout {
  display: grid;
  grid-template-columns: minmax(190px, 250px) minmax(0, 1fr);
  gap: 12px;
  flex: 1;
}
.script-list {
  background: var(--peel-surface);
  border: 1px solid var(--peel-border);
  border-radius: 8px;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
}
.script-list h2 {
  font-size: 15px;
  margin: 0;
}
.script-list nav {
  display: grid;
  gap: 4px;
  max-height: 65vh;
  overflow: auto;
}
.script-list nav a {
  padding: 9px;
  color: var(--peel-text);
  text-decoration: none;
  overflow-wrap: anywhere;
  border-radius: 5px;
}
.script-list nav a[aria-current='page'] {
  color: var(--peel-accent);
  background: var(--peel-raised);
}
.personal-content {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.metadata {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
input,
select,
button {
  border: 1px solid var(--peel-border);
  background: var(--peel-raised);
  color: var(--peel-text);
  border-radius: 6px;
  padding: 8px 11px;
}
input {
  flex: 1;
  max-width: 420px;
}
button {
  cursor: pointer;
}
button:disabled {
  opacity: 0.5;
  cursor: default;
}
.primary {
  background: var(--peel-accent);
  color: #141414;
  font-weight: 600;
}
.welcome {
  flex: 1;
  display: grid;
  place-content: center;
  justify-items: start;
  padding: 24px;
  border: 1px solid var(--peel-border);
  border-radius: 8px;
}
.error {
  border: 1px solid var(--peel-error);
  padding: 12px;
  border-radius: 6px;
  color: var(--peel-error);
}
.error button,
.dialog button {
  margin-right: 6px;
}
.dialog-backdrop {
  position: fixed;
  inset: 0;
  background: #000a;
  display: grid;
  place-items: center;
  z-index: 100;
}
.dialog {
  padding: 24px;
  margin: 12px;
  border: 1px solid var(--peel-border);
  border-radius: 12px;
  background: var(--peel-surface);
}
@media (max-width: 760px) {
  .personal-layout {
    grid-template-columns: 1fr;
  }
  .script-list nav {
    max-height: 140px;
  }
}
</style>
