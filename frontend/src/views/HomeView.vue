<script setup lang="ts">
import { t } from '@/i18n'
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Printer, Settings } from '@lucide/vue'
import { useProjectStore } from '@/stores/projects'
import peelLogo from '@/assets/peel-logo.png'
import ReceivedInvitations from '@/components/ReceivedInvitations.vue'
import { useAuthStore } from '@/stores/auth'
import { useTutorialStore } from '@/stores/tutorial'

const auth = useAuthStore()
const tutorial = useTutorialStore()
const guided = ref(false)
function startTutorial() {
  guided.value = true
  newProjectName.value = t('tutorialTitle')
  void openCreate()
}

const router = useRouter()
const route = useRoute()
const fromIntegrations = computed(() => route.query.create === 'api-token')
const projectStore = useProjectStore()
const newProjectName = ref('')
const nameInput = ref<HTMLInputElement | null>(null)
const createButton = ref<HTMLButtonElement | null>(null)
const isCreating = ref(false)
const isLoading = ref(true)
const showCreate = ref(false)
const loadError = ref<string | null>(null)
const createError = ref<string | null>(null)
const tutorialLoadStatus = ref<'loading' | 'ready' | 'failed'>('loading')
let tutorialRequest = 0
const projectFilter = ref('active')
const tutorialProject = computed(() => {
  if (isLoading.value || loadError.value || tutorial.state?.status !== 'IN_PROGRESS') return
  return projectStore.projects.find(
    (project) =>
      project.projectIdApi?.id === tutorial.state?.projectId && project.state === 'ACTIVE',
  )
})
const visibleProjects = computed(() =>
  projectStore.projects.filter((project) =>
    projectFilter.value === 'archived'
      ? project.state === 'ARCHIVED'
      : project.state !== 'ARCHIVED',
  ),
)

async function loadProjects(): Promise<void> {
  isLoading.value = true
  loadError.value = null
  try {
    await projectStore.loadProjects()
  } catch {
    loadError.value = t('projectsCouldNotBeLoadedCheckYourConnectionAnd')
  } finally {
    isLoading.value = false
  }
}
async function loadTutorial(): Promise<void> {
  const request = ++tutorialRequest
  tutorialLoadStatus.value = 'loading'
  try {
    await tutorial.load()
    if (request === tutorialRequest) tutorialLoadStatus.value = 'ready'
  } catch {
    if (request === tutorialRequest) tutorialLoadStatus.value = 'failed'
  }
}
function continueTutorial(projectId: string | undefined) {
  if (!projectId) return
  tutorial.resume()
  void router.push({ name: 'project', params: { projectId } })
}
async function openCreate(): Promise<void> {
  showCreate.value = true
  await nextTick()
  nameInput.value?.focus()
}
async function cancelCreate(): Promise<void> {
  if (isCreating.value) return
  if (fromIntegrations.value) {
    await router.push({ name: 'integrations' })
    return
  }
  showCreate.value = false
  guided.value = false
  newProjectName.value = ''
  createError.value = null
  await nextTick()
  createButton.value?.focus()
}
async function createProject(): Promise<void> {
  const name = newProjectName.value.trim()
  if (!name || isCreating.value) return
  isCreating.value = true
  createError.value = null
  try {
    if (guided.value) {
      const state = await tutorial.start(name)
      if (state.status === 'IN_PROGRESS' && state.projectId) {
        tutorial.resume()
        await router.push({ name: 'project', params: { projectId: state.projectId } })
      }
      showCreate.value = false
      guided.value = false
      newProjectName.value = ''
      return
    }
    const project = await projectStore.createProject(name)
    const id = project.projectIdApi?.id
    if (!id) throw new Error(t('missingProjectId'))
    await router.push(
      fromIntegrations.value
        ? { name: 'integrations', query: { project: id } }
        : { name: 'project', params: { projectId: id } },
    )
  } catch {
    createError.value = t('theProjectCouldNotBeCreatedPleaseTryAgain')
  } finally {
    isCreating.value = false
  }
}
onMounted(loadProjects)
onMounted(() => {
  if (fromIntegrations.value) void openCreate()
})
watch(
  () => auth.userId,
  (userId) => {
    if (userId) void loadTutorial()
  },
  { immediate: true },
)
</script>

<template>
  <main class="home-view">
    <section class="projects-section" aria-labelledby="projects-title">
      <div class="projects-heading">
        <img
          :src="peelLogo"
          :alt="t('peelBananaLogo')"
          class="welcome-logo"
          width="112"
          height="96"
        />
        <div class="projects-intro">
          <h1 id="projects-title">{{ t('projects') }}</h1>
          <p>{{ t('yourDocumentsScriptsAndRenderConfigurations') }}</p>
        </div>
        <button
          ref="createButton"
          class="primary-button"
          :aria-expanded="showCreate"
          aria-controls="new-project-form"
          @click="openCreate"
        >
          <span aria-hidden="true">＋</span>{{ t('newProject') }}
        </button>
      </div>
      <ReceivedInvitations />
      <section
        v-if="
          !showCreate &&
          tutorialLoadStatus === 'ready' &&
          (tutorial.state?.status === 'NOT_STARTED' || tutorialProject)
        "
        class="tutorial-entry"
      >
        <strong>{{ t('tutorialTitle') }}</strong>
        <button
          v-if="tutorialProject"
          class="primary-button"
          @click="continueTutorial(tutorialProject.projectIdApi?.id)"
        >
          {{ t('tutorialContinue', { name: tutorialProject.name }) }}
        </button>
        <template v-else>
          <span>{{ t('tutorialIntro') }}</span>
          <button class="primary-button" @click="startTutorial">{{ t('tutorialStart') }}</button>
        </template>
      </section>
      <div v-if="auth.userId && tutorialLoadStatus === 'failed'" class="tutorial-entry">
        <span role="alert">{{ t('tutorialStatusUnavailable') }}</span>
        <button class="quiet-button" @click="loadTutorial">{{ t('tryAgain') }}</button>
      </div>
      <p v-if="showCreate && guided">{{ t('tutorialCreate') }}</p>
      <div class="project-collection" :aria-busy="isLoading">
        <label class="project-filter"
          >{{ t('show')
          }}<select v-model="projectFilter" :aria-label="t('projectStatus')">
            <option value="active">{{ t('activeProjects') }}</option>
            <option value="archived">{{ t('archivedProjects') }}</option>
          </select></label
        >
        <form
          v-if="showCreate"
          id="new-project-form"
          class="create-project"
          @submit.prevent="createProject"
          @keydown.esc.prevent="cancelCreate"
        >
          <span class="new-project-icon" aria-hidden="true">＋</span>
          <label class="sr-only" for="new-project-name">{{ t('newProjectName') }}</label>
          <input
            id="new-project-name"
            ref="nameInput"
            v-model="newProjectName"
            :disabled="isCreating"
            :placeholder="t('newProjectName')"
            required
            :aria-invalid="!!createError"
            :aria-describedby="createError ? 'create-project-error' : undefined"
          />
          <div class="create-actions">
            <button
              class="primary-button"
              type="submit"
              :disabled="!newProjectName.trim() || isCreating"
            >
              {{ isCreating ? t('creating') : t('create') }}
            </button>
            <button type="button" class="quiet-button" :disabled="isCreating" @click="cancelCreate">
              {{ t('cancel') }}
            </button>
          </div>
          <p v-if="createError" id="create-project-error" role="alert" class="project-error">
            {{ createError }}
          </p>
        </form>
        <div v-if="isLoading" class="collection-message" role="status">
          {{ t('loadingProjects') }}
        </div>
        <div v-else-if="loadError" class="collection-message">
          <p role="alert" class="project-error">{{ loadError }}</p>
          <button class="quiet-button" @click="loadProjects">{{ t('tryAgain') }}</button>
        </div>
        <div v-else-if="!visibleProjects.length" class="collection-message">
          <p>{{ t('noProjectsYetCreateYourFirstProjectToGet') }}</p>
        </div>
        <nav v-else :aria-label="t('projects')" class="project-list">
          <div
            v-for="project in visibleProjects"
            :key="project.projectIdApi?.id"
            class="project-entry"
          >
            <RouterLink
              :key="project.projectIdApi?.id"
              class="project-row"
              :to="{ name: 'project', params: { projectId: project.projectIdApi?.id } }"
            >
              <svg
                class="folder-icon"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.7"
                aria-hidden="true"
              >
                <path
                  d="M3 7V5a1 1 0 0 1 1-1h5l2 3h9a1 1 0 0 1 1 1v11a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1Z"
                />
              </svg>
              <strong>{{ project.name }}</strong
              ><span class="project-description"
                >{{ project.description || t('documentsScriptsRenderConfigurations')
                }}{{ project.state === 'DELETING' ? t('cleanupIncomplete') : '' }}</span
              ><span class="open-arrow" aria-hidden="true">→</span>
            </RouterLink>
            <RouterLink
              v-if="project.state !== 'DELETING'"
              class="manage-project project-print-jobs"
              :to="`/projects/${project.projectIdApi?.id}/print-jobs`"
              :title="t('printJobs')"
              :aria-label="t('printJobs')"
              ><Printer :size="18" aria-hidden="true"
            /></RouterLink>
            <RouterLink
              class="manage-project"
              :to="`/projects/${project.projectIdApi?.id}/settings`"
              :title="t('settings')"
              :aria-label="t('settings')"
              ><Settings :size="18" aria-hidden="true"
            /></RouterLink>
          </div>
        </nav>
      </div>
    </section>
  </main>
</template>

<style scoped>
.tutorial-entry {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin: 16px 0;
  padding: 16px;
  background: var(--peel-surface);
  border: 1px solid var(--peel-border);
  border-radius: 10px;
}
.tutorial-entry span {
  flex: 1 1 240px;
  color: var(--peel-muted);
}
.tutorial-entry .primary-button {
  white-space: normal;
  overflow-wrap: anywhere;
}
.project-filter {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px 28px;
  border-bottom: 1px solid var(--peel-border);
  color: var(--peel-muted);
}
.project-entry {
  display: flex;
  align-items: center;
  border-bottom: 1px solid var(--peel-border);
}
.project-entry .project-row {
  flex: 1;
  min-width: 0;
  border-bottom: 0;
}
.manage-project {
  margin-right: 24px;
  color: var(--peel-accent);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  border-radius: 8px;
}
.manage-project.project-print-jobs {
  margin-right: 8px;
}
.manage-project:hover {
  background: var(--peel-raised);
}
.home-view {
  min-height: calc(100dvh - var(--app-header-height));
  padding: 56px 32px;
  background: var(--peel-background);
}
.projects-section {
  max-width: 1120px;
  margin: 0 auto;
}
.projects-heading {
  display: flex;
  align-items: center;
  gap: 22px;
  margin-bottom: 28px;
}
.welcome-logo {
  object-fit: contain;
  flex-shrink: 0;
}
.projects-intro {
  flex: 1;
}
h1 {
  font-size: clamp(28px, 4vw, 40px);
  font-weight: 700;
  letter-spacing: -0.04em;
  line-height: 1.2;
  margin-bottom: 8px;
}
.projects-intro p {
  color: var(--peel-muted);
}
.project-collection {
  border: 1px solid var(--peel-border);
  border-radius: 12px;
  overflow: hidden;
  background: var(--peel-surface);
}
.project-row {
  display: grid;
  grid-template-columns: 32px minmax(0, 1fr) minmax(0, 1.25fr) 24px;
  gap: 20px;
  align-items: center;
  min-height: 88px;
  padding: 18px 28px;
  color: var(--peel-text);
  text-decoration: none;
  border-bottom: 1px solid var(--peel-border);
  transition: background 140ms;
}
.project-row:last-child {
  border-bottom: 0;
}
.project-row:hover,
.project-row:focus-visible {
  background: var(--peel-raised);
}
.project-row strong {
  font-size: 16px;
  font-weight: 600;
  overflow-wrap: anywhere;
}
.folder-icon {
  width: 28px;
  height: 28px;
  color: var(--peel-accent);
}
.project-description {
  color: var(--peel-muted);
  font-size: 13px;
}
.open-arrow {
  font-size: 25px;
  color: var(--peel-muted);
}
.project-row:hover .open-arrow {
  color: var(--peel-accent);
}
.create-project {
  display: grid;
  grid-template-columns: 32px minmax(0, 1fr) auto;
  align-items: center;
  gap: 20px;
  padding: 18px 28px;
  border-bottom: 1px solid var(--peel-border);
  background: var(--peel-raised);
}
.new-project-icon {
  font-size: 28px;
  color: var(--peel-muted);
}
.create-project input {
  width: min(100%, 420px);
}
.create-actions {
  display: flex;
  gap: 10px;
}
.project-error {
  color: var(--peel-error);
  grid-column: 2 / -1;
}
.collection-message {
  padding: 32px 28px;
  color: var(--peel-muted);
  display: flex;
  gap: 16px;
  align-items: center;
  flex-wrap: wrap;
}
@media (max-width: 680px) {
  .home-view {
    padding: 28px 16px;
  }
  .projects-heading {
    flex-wrap: wrap;
    gap: 12px;
  }
  .welcome-logo {
    width: 72px;
    height: 72px;
  }
  .projects-intro {
    min-width: 180px;
  }
  .projects-intro p {
    font-size: 13px;
  }
  .project-description {
    display: none;
  }
  .project-row {
    grid-template-columns: 28px minmax(0, 1fr) 24px;
    padding: 18px;
    gap: 14px;
    min-height: 76px;
  }
  .create-project {
    padding: 18px;
    gap: 12px;
    grid-template-columns: 28px minmax(0, 1fr);
  }
  .create-actions {
    grid-column: 2;
  }
  .project-error {
    grid-column: 1 / -1;
  }
}
</style>
