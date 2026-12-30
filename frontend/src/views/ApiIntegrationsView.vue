<script setup lang="ts">
import { api } from '@/adapter/client'
import { formatDateTime, t, type MessageKey } from '@/i18n'
import { useAuthStore } from '@/stores/auth'
import type { components } from '@/types/api'
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'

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
}
const auth = useAuthStore()
const route = useRoute()
const projects = ref<Project[]>([])
const tokens = ref<Token[]>([])
const name = ref('')
const projectId = ref('')
const expiresInDays = ref(30)
const scopes = ref<Scope[]>(['SCRIPTS_READ'])
const loading = ref(true)
const saving = ref(false)
const revoking = ref<string | null>(null)
const error = ref<MessageKey | null>(null)
const issued = ref<IssuedToken | null>(null)
const copied = ref(false)
const labels = new Map(
  groups.flatMap((group) =>
    group.options.map(({ scope, label }) => [scope, [group.title, label]] as const),
  ),
)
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
  issued.value = null
  copied.value = false
}

function projectName(id: string) {
  return projects.value.find((project) => project.projectIdApi?.id === id)?.name ?? id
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
    const requestedProject = route.query.project
    if (
      typeof requestedProject === 'string' &&
      projects.value.some((project) => project.projectIdApi?.id === requestedProject)
    ) {
      projectId.value = requestedProject
    } else if (projects.value.length === 1)
      projectId.value = projects.value[0]?.projectIdApi?.id ?? ''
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
  if (!issued.value) return
  try {
    await navigator.clipboard.writeText(issued.value.token)
    copied.value = true
  } catch {
    error.value = 'apiTokenCopyError'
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
      <section v-if="issued" class="token-secret" aria-labelledby="issued-token">
        <h2 id="issued-token">{{ t('apiTokenIssued') }}</h2>
        <p>{{ t('apiTokenSecretHint') }}</p>
        <input
          :value="issued.token"
          :aria-label="t('apiTokenIssued')"
          readonly
          autocomplete="off"
          spellcheck="false"
          @focus="($event.target as HTMLInputElement).select()"
        />
        <div class="token-actions">
          <button type="button" @click="copySecret">{{ t('apiTokenCopy') }}</button>
          <button type="button" @click="dismissSecret">{{ t('apiTokenDismiss') }}</button>
          <span v-if="copied" role="status">{{ t('apiTokenCopied') }}</span>
        </div>
      </section>
      <section aria-labelledby="create-token">
        <h2 id="create-token">{{ t('apiTokenCreate') }}</h2>
        <div v-if="projects.length === 0" class="project-empty-state">
          <h3>{{ t('apiTokenNoProjectsTitle') }}</h3>
          <p>{{ t('apiTokenNoProjects') }}</p>
          <RouterLink class="primary-button" :to="{ name: 'home', query: { create: 'api-token' } }">
            {{ t('apiTokenCreateProject') }}
          </RouterLink>
        </div>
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
        <ul v-else class="token-list">
          <li v-for="token in tokens" :key="token.id">
            <div>
              <strong>{{ token.name }}</strong>
              <p>
                {{ projectName(token.projectId) }} · {{ t(statusLabels[token.status]) }} ·
                {{ t('apiTokenExpires', { when: formatDateTime(token.expiresAt) }) }}
              </p>
              <p>{{ token.scopes.map(scopeLabel).join(', ') }}</p>
            </div>
            <button
              v-if="token.status === 'ACTIVE'"
              type="button"
              :disabled="!!revoking"
              @click="revoke(token)"
            >
              {{ t('apiTokenRevoke') }}
            </button>
          </li>
        </ul>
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
.project-empty-state {
  display: grid;
  justify-items: start;
  gap: 0.75rem;
  padding: clamp(1rem, 3vw, 2rem);
  background: var(--peel-surface);
  border: 1px solid var(--peel-border);
  border-radius: 12px;
}
.project-empty-state h3,
.project-empty-state p {
  margin: 0;
}
.project-empty-state p {
  color: var(--peel-muted);
}
.project-empty-state a {
  display: inline-flex;
  align-items: center;
  padding: 8px 14px;
  border: 1px solid var(--peel-accent);
  border-radius: 8px;
  text-decoration: none;
}
.project-empty-state a:hover {
  filter: brightness(1.1);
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
  padding: 1rem;
  border: 1px solid currentColor;
  border-radius: 0.4rem;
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
  padding: 0;
  list-style: none;
}
.token-list li {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
  padding-block: 0.8rem;
}
.token-list p {
  margin: 0.25rem 0;
  overflow-wrap: anywhere;
}
</style>
