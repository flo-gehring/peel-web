<script setup lang="ts">
import { api } from '@/adapter/client'
import { formatDateTime, t, type MessageKey } from '@/i18n'
import { useAuthStore } from '@/stores/auth'
import type { components } from '@/types/api'
import { computed, onMounted, ref, watch } from 'vue'

type Scope = components['schemas']['ApiTokenScope']
type Token = components['schemas']['ApiTokenSummary']
type IssuedToken = components['schemas']['CreatedApiToken']
type Project = components['schemas']['ProjectSummary']

const groups: {
  title: MessageKey
  options: { scope: Scope; label: MessageKey; requires?: Scope }[]
}[] = [
  {
    title: 'scripts',
    options: [
      { scope: 'SCRIPTS_READ', label: 'apiTokenRead' },
      { scope: 'SCRIPTS_WRITE', label: 'apiTokenWrite', requires: 'SCRIPTS_READ' },
      { scope: 'SCRIPTS_RUN', label: 'apiTokenRun' },
    ],
  },
  {
    title: 'documents',
    options: [
      { scope: 'DOCUMENTS_READ', label: 'apiTokenRead' },
      { scope: 'DOCUMENTS_WRITE', label: 'apiTokenWrite', requires: 'DOCUMENTS_READ' },
      { scope: 'DOCUMENTS_PREVIEW', label: 'apiTokenPreview' },
    ],
  },
  {
    title: 'renderConfigurations',
    options: [
      { scope: 'RENDER_CONFIGS_READ', label: 'apiTokenRead' },
      { scope: 'RENDER_CONFIGS_WRITE', label: 'apiTokenWrite', requires: 'RENDER_CONFIGS_READ' },
    ],
  },
  {
    title: 'printJobs',
    options: [
      { scope: 'PRINT_JOBS_READ', label: 'apiTokenReadPrintJobs' },
      { scope: 'PRINT_JOBS_RUN', label: 'apiTokenRunPrintJobs' },
    ],
  },
]

const statusLabels: Record<Token['status'], MessageKey> = {
  ACTIVE: 'apiTokenActive',
  EXPIRED: 'apiTokenExpired',
  REVOKED: 'apiTokenRevoked',
  PROJECT_DELETING: 'apiTokenProjectDeleting',
  PROJECT_DELETED: 'apiTokenProjectDeleted',
  PROJECT_ACCESS_REVOKED: 'apiTokenProjectAccessRevoked',
}
const auth = useAuthStore()
const projects = ref<Project[]>([])
const tokens = ref<Token[]>([])
const name = ref('')
const projectId = ref('')
const expiresInDays = ref(30)
const scopes = ref<Scope[]>(
  groups
    .filter((group) => group.title !== 'printJobs')
    .flatMap((group) => group.options.map(({ scope }) => scope)),
)
const loading = ref(true)
const saving = ref(false)
const revoking = ref<string | null>(null)
const error = ref<MessageKey | null>(null)
const issued = ref<IssuedToken | null>(null)
const secretDialog = ref<HTMLDialogElement | null>(null)
const copied = ref(false)
const copyFailed = ref(false)
const labels = new Map(
  groups.flatMap((group) =>
    group.options.map(({ scope, label }) => [scope, [group.title, label]] as const),
  ),
)
const projectNames = computed(() => {
  const names = new Map<string, string>()
  for (const project of projects.value) {
    if (project.projectIdApi?.id) {
      names.set(project.projectIdApi.id, project.name || project.projectIdApi.id)
    }
  }
  return names
})
const tokenGroups = computed(() => {
  const current: Token[] = []
  const blocked: Token[] = []
  for (const token of tokens.value) {
    if (token.status === 'ACTIVE' || token.status === 'EXPIRED') current.push(token)
    else blocked.push(token)
  }
  return [
    { section: 'current', tokens: current },
    { section: 'blocked', tokens: blocked },
  ] as const
})
const canCreate = computed(
  () =>
    !!name.value.trim() &&
    !!projectId.value &&
    scopes.value.length > 0 &&
    Number.isInteger(expiresInDays.value) &&
    expiresInDays.value >= 1 &&
    expiresInDays.value <= 90,
)

watch(
  () => auth.sessionExpired,
  (expired) => {
    if (expired) dismissSecret()
  },
)

watch(
  issued,
  (token) => {
    if (token) secretDialog.value?.showModal()
  },
  { flush: 'post' },
)

function setScope(scope: Scope, checked: boolean) {
  const updated = new Set(scopes.value)
  if (checked) updated.add(scope)
  else updated.delete(scope)
  for (const option of groups.flatMap((group) => group.options)) {
    if (!option.requires || !updated.has(option.scope)) continue
    if (!checked && option.requires === scope) updated.delete(option.scope)
    else updated.add(option.requires)
  }
  scopes.value = [...updated]
}

function dismissSecret() {
  secretDialog.value?.close()
  issued.value = null
  copied.value = false
  copyFailed.value = false
}

function scopeLabel(scope: Scope) {
  const keys = labels.get(scope)
  return keys ? `${t(keys[0])} · ${t(keys[1])}` : scope
}

async function load() {
  loading.value = true
  error.value = null
  try {
    const [tokenResponse, projectResponse] = await Promise.all([
      api.GET('/api/me/tokens'),
      api.GET('/api/projects/list'),
    ])
    if (!tokenResponse.response.ok || !projectResponse.response.ok) throw new Error()
    tokens.value = tokenResponse.data ?? []
    projects.value = (projectResponse.data ?? []).filter((project) => project.state !== 'DELETING')
    if (projects.value.length === 1) projectId.value = projects.value[0]?.projectIdApi?.id ?? ''
  } catch {
    error.value = 'apiTokenLoadError'
  } finally {
    loading.value = false
  }
}

async function create() {
  if (!canCreate.value || saving.value || issued.value) return
  saving.value = true
  error.value = null
  try {
    const { data } = await api.POST('/api/me/tokens', {
      body: {
        name: name.value.trim(),
        projectId: projectId.value,
        expiresInDays: expiresInDays.value,
        scopes: scopes.value,
      },
    })
    if (!data) throw new Error()
    tokens.value.unshift(data.metadata)
    name.value = ''
    if (!auth.sessionExpired) issued.value = data
  } catch {
    error.value = 'apiTokenCreateError'
  } finally {
    saving.value = false
  }
}

async function copySecret() {
  const token = issued.value
  if (!token) return
  copyFailed.value = false
  try {
    await navigator.clipboard.writeText(token.token)
    if (issued.value === token) copied.value = true
  } catch {
    if (issued.value === token) {
      copied.value = false
      copyFailed.value = true
    }
  }
}

async function revoke(token: Token) {
  if (revoking.value || !window.confirm(t('apiTokenConfirmRevoke', { name: token.name }))) return
  revoking.value = token.id
  error.value = null
  try {
    const { response } = await api.DELETE('/api/me/tokens/{tokenId}', {
      params: { path: { tokenId: token.id } },
    })
    if (!response.ok) throw new Error()
    tokens.value = tokens.value.map((item) =>
      item.id === token.id ? { ...item, status: 'REVOKED' } : item,
    )
    if (issued.value?.metadata.id === token.id) dismissSecret()
  } catch {
    error.value = 'apiTokenRevokeError'
  } finally {
    revoking.value = null
  }
}

onMounted(load)
</script>

<template>
  <main class="integrations-page">
    <h1>{{ t('apiIntegrations') }}</h1>
    <p>{{ t('apiTokenIntro') }}</p>
    <p v-if="error" role="alert">{{ t(error) }}</p>
    <p v-if="loading" role="status">{{ t('loading') }}</p>
    <button v-else-if="error === 'apiTokenLoadError'" type="button" @click="load">
      {{ t('tryAgain') }}
    </button>
    <template v-else>
      <dialog
        v-if="issued"
        ref="secretDialog"
        class="token-secret"
        aria-labelledby="issued-token"
        aria-describedby="issued-token-hint"
        @cancel.prevent="dismissSecret"
      >
        <h2 id="issued-token">{{ t('apiTokenIssued') }}</h2>
        <p id="issued-token-hint">{{ t('apiTokenSecretHint') }}</p>
        <input
          :value="issued.token"
          :aria-label="t('apiTokenIssued')"
          readonly
          autocomplete="off"
          spellcheck="false"
          @focus="($event.target as HTMLInputElement).select()"
        />
        <div class="token-actions">
          <button type="button" autofocus @click="copySecret">{{ t('apiTokenCopy') }}</button>
          <button type="button" @click="dismissSecret">{{ t('apiTokenDismiss') }}</button>
          <span v-if="copied" role="status">{{ t('apiTokenCopied') }}</span>
        </div>
        <p v-if="copyFailed" role="alert">{{ t('apiTokenCopyError') }}</p>
      </dialog>
      <section aria-labelledby="create-token">
        <h2 id="create-token">{{ t('apiTokenCreate') }}</h2>
        <p v-if="projects.length === 0">{{ t('apiTokenNoProjects') }}</p>
        <form v-else @submit.prevent="create">
          <fieldset :disabled="saving || !!issued" class="token-form">
            <label>{{ t('name') }} <input v-model="name" required maxlength="100" /></label>
            <label
              >{{ t('project') }}
              <select v-model="projectId" required>
                <option value="" disabled>{{ t('apiTokenSelectProject') }}</option>
                <option
                  v-for="project in projects"
                  :key="project.projectIdApi?.id"
                  :value="project.projectIdApi?.id"
                >
                  {{ project.name }}
                </option>
              </select>
            </label>
            <label
              >{{ t('apiTokenLifetime') }}
              <input v-model.number="expiresInDays" type="number" min="1" max="90" required />
            </label>
            <div class="token-scope-groups">
              <fieldset v-for="group in groups" :key="group.title">
                <legend>{{ t(group.title) }}</legend>
                <label v-for="option in group.options" :key="option.scope" class="token-scope">
                  <input
                    type="checkbox"
                    :checked="scopes.includes(option.scope)"
                    @change="setScope(option.scope, ($event.target as HTMLInputElement).checked)"
                  />
                  {{ t(option.label) }}
                </label>
              </fieldset>
            </div>
            <p>{{ t('apiTokenScopeHint') }}</p>
            <button type="submit" :disabled="!canCreate">{{ t('apiTokenCreate') }}</button>
          </fieldset>
        </form>
      </section>
      <section aria-labelledby="existing-tokens">
        <h2 id="existing-tokens">{{ t('apiTokenList') }}</h2>
        <p v-if="tokens.length === 0">{{ t('apiTokenEmpty') }}</p>
        <template v-for="group in tokenGroups" :key="group.section">
          <component
            :is="group.section === 'blocked' ? 'details' : 'div'"
            v-if="group.tokens.length"
            :class="{ 'blocked-tokens': group.section === 'blocked' }"
          >
            <summary v-if="group.section === 'blocked'">
              {{ t('apiTokenBlockedList') }} ({{ group.tokens.length }})
            </summary>
            <ul class="token-list">
              <li v-for="token in group.tokens" :key="token.id" class="token-card">
                <div class="token-card-header">
                  <strong>{{ token.name }}</strong>
                  <button
                    v-if="token.status === 'ACTIVE' || token.status === 'PROJECT_ACCESS_REVOKED'"
                    type="button"
                    :disabled="!!revoking"
                    @click="revoke(token)"
                  >
                    {{ t('apiTokenRevoke') }}
                  </button>
                </div>
                <dl class="token-metadata">
                  <div>
                    <dt>{{ t('apiTokenStatus') }}</dt>
                    <dd>
                      <span
                        class="status-badge"
                        :class="`status-${token.status.toLowerCase().replaceAll('_', '-')}`"
                      >
                        {{ t(statusLabels[token.status]) }}
                      </span>
                    </dd>
                  </div>
                  <div>
                    <dt>{{ t('project') }}</dt>
                    <dd>
                      <RouterLink
                        v-if="
                          !token.status.startsWith('PROJECT_') && projectNames.has(token.projectId)
                        "
                        :to="{ name: 'project', params: { projectId: token.projectId } }"
                      >
                        {{ projectNames.get(token.projectId) }}
                      </RouterLink>
                      <span v-else>{{ token.projectId }}</span>
                      <span v-if="token.projectArchived" class="project-archived">
                        {{ t('apiTokenProjectArchived') }}
                      </span>
                    </dd>
                  </div>
                  <div>
                    <dt>{{ t('expires') }}</dt>
                    <dd>
                      <time :datetime="token.expiresAt">{{ formatDateTime(token.expiresAt) }}</time>
                    </dd>
                  </div>
                  <div class="token-permissions">
                    <dt>{{ t('apiTokenPermissions') }}</dt>
                    <dd>{{ token.scopes.map(scopeLabel).join(', ') }}</dd>
                  </div>
                </dl>
              </li>
            </ul>
          </component>
        </template>
      </section>
    </template>
  </main>
</template>

<style scoped>
.integrations-page {
  box-sizing: border-box;
  width: min(60rem, 100%);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2rem);
}
.integrations-page section {
  margin-block: 1.5rem;
}
.token-form {
  border: 0;
  padding: 0;
  margin: 0;
  min-width: 0;
}
.token-form > label {
  display: grid;
  gap: 0.35rem;
  max-width: 28rem;
  margin-block: 0.75rem;
}
.token-scope-groups {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 12rem), 1fr));
  gap: 0.75rem;
}
.token-scope-groups fieldset {
  border: 1px solid currentColor;
  border-radius: 0.4rem;
  margin: 0;
  min-width: 0;
}
.token-scope {
  display: flex;
  align-items: flex-start;
  gap: 0.45rem;
  margin-block: 0.3rem;
}
.token-secret {
  position: fixed;
  inset: 50dvh auto auto 50dvw;
  margin: 0;
  transform: translate(-50%, -50%);
  box-sizing: border-box;
  width: min(32rem, calc(100dvw - 2rem));
  height: fit-content;
  max-height: calc(100dvh - 2rem);
  overflow: auto;
  padding: 1rem;
  border: 1px solid currentColor;
  border-radius: 0.4rem;
  background: var(--peel-surface);
  color: var(--peel-text);
}
.token-secret::backdrop {
  background: rgba(0, 0, 0, 0.65);
}
.token-secret input {
  width: 100%;
  box-sizing: border-box;
  font-family: monospace;
}
.token-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.6rem;
  margin-top: 0.75rem;
}
.token-list {
  display: grid;
  gap: 0.75rem;
  padding: 0;
  margin: 0;
  list-style: none;
}
.token-card,
.blocked-tokens {
  border: 1px solid var(--peel-border);
  border-radius: 0.5rem;
  padding: 0.9rem 1rem;
}
.token-card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 0.6rem;
  overflow-wrap: anywhere;
}
.token-metadata {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 10rem), 1fr));
  gap: 0.75rem 1rem;
  margin: 0.75rem 0 0;
}
.token-metadata dt {
  margin-bottom: 0.25rem;
  font-size: 0.875rem;
  color: var(--peel-muted);
}
.token-metadata dd {
  margin: 0;
  overflow-wrap: anywhere;
}
.token-permissions {
  grid-column: 1 / -1;
}
.status-badge {
  display: inline-block;
  padding: 4px 10px;
  border: 1px solid;
  border-radius: 999px;
  font-size: 0.8125rem;
  font-weight: 600;
}
.status-active {
  border-color: #4f9d67;
  color: #9ee3b1;
  background: #9ee3b10d;
}
.status-expired {
  border-color: #b5894c;
  color: #e7b76b;
  background: #e7b76b0d;
}
.status-revoked,
.status-project-deleting,
.status-project-deleted,
.status-project-access-revoked {
  border-color: #c97777;
  color: var(--peel-error);
  background: #ffaca00d;
}
.project-archived {
  display: block;
  margin-top: 0.25rem;
  font-size: 0.8125rem;
  color: #e7b76b;
}
.blocked-tokens {
  margin-top: 1rem;
}
.blocked-tokens summary {
  cursor: pointer;
  font-weight: 600;
}
.blocked-tokens[open] .token-list {
  margin-top: 0.75rem;
}
</style>
