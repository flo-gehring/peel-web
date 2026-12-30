<script setup lang="ts">
import { t } from '@/i18n'
import { usePersonalPlayground } from '@/composables/usePersonalPlayground'
import ScriptWorkspace from '@/components/playground/ScriptWorkspace.vue'
import UnsavedChangesDialog from '@/components/playground/UnsavedChangesDialog.vue'
import { examples } from '@/playground/examples'

const {
  scripts,
  auth,
  route,
  loading,
  deleting,
  error,
  conflict,
  epoch,
  prompt,
  loadRoute,
  persist,
  finishPrompt,
  startNew,
  chooseExample,
  reload,
  copyConflict,
  remove,
  saveShortcut,
} = usePersonalPlayground()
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
    <UnsavedChangesDialog v-if="prompt" @choice="finishPrompt" />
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
.error button {
  margin-right: 6px;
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
