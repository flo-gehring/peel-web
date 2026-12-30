<script setup lang="ts">
import { locale, t } from '@/i18n'
import { onUnmounted, shallowRef, watch, type DefineComponent } from 'vue'
import {
  onBeforeRouteLeave,
  onBeforeRouteUpdate,
  useRoute,
  useRouter,
  type RouteLocationNormalized,
} from 'vue-router'
import { DockviewVue, themeAbyss, type DockviewReadyEvent, type DockviewApi } from 'dockview-vue'
import { useProjectFileStore } from '@/stores/projectFiles'
import { renderConfigurationSchema } from '@/adapter/renderConfigurationSchema'
import type { PeelWorkspaceDocument } from '@/adapter/ClientTypeDefinition'
import { useEditorDraftStore } from '@/stores/editorDrafts'
import { useDocumentDraftStore, type DocumentDraft } from '@/stores/documentDrafts'
import { useDocumentPreviewStore } from '@/stores/documentPreview'
import { useWorkspaceSelectionStore } from '@/stores/workspaceSelection'
import { ProjectLoadError, useProjectStore } from '@/stores/projects'
import { useRunOutputStore } from '@/stores/runOutput'
import { useRunBindingsStore } from '@/stores/runBindings'

// Mandatory CSS theme import for Dockview
import 'dockview-vue/dist/styles/dockview.css'
import TutorialPanel from '@/components/TutorialPanel.vue'
// Import panel components
import FileTreePanel from '../components/FileTreePanel.vue'
import EditorPanel from '../components/EditorPanel.vue'
import DocumentPanel from '../components/DocumentPanel.vue'
import BindingsPanel from '../components/BindingsPanel.vue'
import OutputPanel from '../components/OutputPanel.vue'
import EditorWelcome from '../components/EditorWelcome.vue'

// 1. Component Registry: Map identifier strings to Vue component definitions
const components: Record<string, DefineComponent<Record<string, unknown>>> = {
  welcome: EditorWelcome as DefineComponent<Record<string, unknown>>,
  fileTree: FileTreePanel as DefineComponent<Record<string, unknown>>,
  editor: EditorPanel as DefineComponent<Record<string, unknown>>,
  documentEditor: DocumentPanel as DefineComponent<Record<string, unknown>>,
  bindings: BindingsPanel as DefineComponent<Record<string, unknown>>,
  output: OutputPanel as DefineComponent<Record<string, unknown>>,
}

const workspaceTheme = {
  ...themeAbyss,
  name: 'peel',
  className: 'dockview-theme-abyss dockview-theme-peel',
  gap: 1,
}

const percentageWidth = (percent: number): number => {
  if (typeof window === 'undefined') return 0
  return Math.round((window.innerWidth * percent) / 100)
}

// Store reference to Dockview API
const dockviewApi = shallowRef<DockviewApi | null>(null)
const editorGroupId = shallowRef<string | null>(null)
const draftStore = useEditorDraftStore()
const documentDraftStore = useDocumentDraftStore()
const documentPreviewStore = useDocumentPreviewStore()
const selectionStore = useWorkspaceSelectionStore()
const projectStore = useProjectStore()
const files = useProjectFileStore()
const output = useRunOutputStore()
const bindings = useRunBindingsStore()
const projectStatus = shallowRef<'loading' | 'ready' | 'unavailable' | 'error'>('loading')
let projectLoadGeneration = 0
const switchError = shallowRef<string | null>(null)
const route = useRoute()
const router = useRouter()
const pendingOpenById = new Map<string, Promise<void>>()
const pendingProjectRoute = shallowRef<RouteLocationNormalized | null>(null)
const skipProjectSwitchGuard = shallowRef(false)
let disposePanelListener: (() => void) | undefined
let lastEditorPanel: string | undefined
onUnmounted(() => {
  ++projectLoadGeneration
  disposePanelListener?.()
  selectionStore.activeScriptId = null
})
function showOutput(inactive = false): void {
  const dock = dockviewApi.value
  if (!dock) return
  const existing = dock.getPanel('output-console')
  if (existing) {
    if (!inactive) existing.api.setActive()
    return
  }
  const bindings = dock.getPanel('bindings-json')
  const editor = dock.groups.find((group) => group.id === editorGroupId.value)
  dock.addPanel({
    id: 'output-console',
    component: 'output',
    title: t('output'),
    inactive,
    position: bindings
      ? { referencePanel: bindings }
      : editor
        ? { referenceGroup: editor, direction: 'right' }
        : undefined,
  })
}
watch(
  () => selectionStore.outputVersion,
  () => showOutput(),
)
watch(locale, () => {
  for (const [id, key] of [
    ['file-tree', 'explorer'],
    ['workspace-welcome', 'start'],
    ['output-console', 'output'],
    ['bindings-json', 'bindings'],
  ] as const)
    dockviewApi.value?.getPanel(id)?.api.setTitle(t(key))
})
function workspaceShortcut(event: KeyboardEvent): void {
  if (!(event.ctrlKey || event.metaKey) || event.altKey || event.isComposing) return
  const panelId = lastEditorPanel
  if (!panelId || !dockviewApi.value?.getPanel(panelId)) return
  const action =
    event.key.toLowerCase() === 's'
      ? 'save'
      : event.key === 'Enter' && !panelId.startsWith('editor-render-config-')
        ? 'execute'
        : null
  if (!action) return
  event.preventDefault()
  event.stopPropagation()
  selectionStore.requestFileAction(
    panelId.replace(/^editor-(script|render-config|document)-/, ''),
    action,
  )
}

async function loadProject(): Promise<void> {
  const projectId = route.params.projectId
  if (typeof projectId !== 'string') return
  const generation = ++projectLoadGeneration
  projectStatus.value = 'loading'
  projectStore.clearActiveProject()
  disposePanelListener?.()
  disposePanelListener = undefined
  dockviewApi.value = null
  editorGroupId.value = null
  lastEditorPanel = undefined
  try {
    await projectStore.loadProject(projectId)
    if (generation === projectLoadGeneration) projectStatus.value = 'ready'
  } catch (error) {
    if (generation !== projectLoadGeneration) return
    projectStatus.value =
      error instanceof ProjectLoadError && (error.status === 403 || error.status === 404)
        ? 'unavailable'
        : 'error'
  }
}

watch(() => route.params.projectId, loadProject, { immediate: true })

function hasDirtyDrafts(): boolean {
  return (
    Object.keys(files.metadataDrafts).some((id) => files.metadataDirty(id)) ||
    Object.values(draftStore.draftsById).some((draft) => draft.dirty) ||
    Object.values(documentDraftStore.draftsById).some((draft) => draft.dirty)
  )
}

function discardDrafts(): void {
  documentPreviewStore.clear()
  files.clear()
  draftStore.clear()
  documentDraftStore.clear()
  selectionStore.clear()
  output.clearRun()
  bindings.setRawJson('{}')
  if (!dockviewApi.value) return
  for (const panelId of Object.keys(dockviewApi.value.toJSON().panels)) {
    if (panelId.startsWith('editor-')) dockviewApi.value.getPanel(panelId)?.api.close()
  }
}

async function continueProjectSwitch(): Promise<void> {
  const target = pendingProjectRoute.value
  pendingProjectRoute.value = null
  if (!target) return
  skipProjectSwitchGuard.value = true
  await router.push(target)
  skipProjectSwitchGuard.value = false
}

async function discardAndSwitch(): Promise<void> {
  discardDrafts()
  await continueProjectSwitch()
}

async function saveAndSwitch(): Promise<void> {
  const project = projectStore.activeProject
  if (!project) return

  switchError.value = null
  const projectId = project.projectIdApi?.id
  if (!projectId) return
  try {
    for (const [id, draft] of Object.entries(draftStore.draftsById)) {
      if (!draft.dirty) continue
      const baseline = files.loaded[id]
      if (!baseline) throw new Error(t('reopenTheFileBeforeSaving'))
      const content =
        baseline.content?.type === 'script'
          ? files.scriptContent(id, draft.content)
          : {
              type: 'render-config' as const,
              ...renderConfigurationSchema.parse(JSON.parse(draft.content)),
            }
      await files.save(projectId, id, {
        ...files.metadata(id),
        content,
      })
      if (draftStore.draftsById[id] === draft) draftStore.markSaved(id)
    }
    for (const [id, draft] of Object.entries(documentDraftStore.draftsById)) {
      if (!draft.dirty) continue
      const baseline = files.loaded[id]
      if (!baseline) throw new Error(t('reopenTheFileBeforeSaving'))
      await files.save(projectId, id, {
        ...files.metadata(id),
        content: {
          type: 'document',
          document: draft.document,
          renderConfigurationId: draft.renderConfigurationId,
        },
      })
      if (documentDraftStore.getDraft(id) === draft) documentDraftStore.markSaved(id)
    }
    for (const id of Object.keys(files.metadataDrafts)) {
      if (!files.metadataDirty(id)) continue
      const baseline = files.loaded[id]
      if (!baseline?.content) throw new Error(t('reopenTheFileBeforeSaving'))
      const content =
        baseline.content.type === 'script'
          ? files.scriptContent(id, draftStore.getDraft(id) ?? baseline.content.source)
          : baseline.content
      await files.save(projectId, id, { ...files.metadata(id), content })
    }
    if (hasDirtyDrafts()) throw new Error(t('filesChangedWhileSavingSaveAgainBeforeSwitching'))
  } catch (error) {
    switchError.value = error instanceof Error ? error.message : t('theFilesCouldNotBeSaved')
    return
  }

  await continueProjectSwitch()
}

onBeforeRouteLeave((to) => {
  if (skipProjectSwitchGuard.value || !hasDirtyDrafts()) {
    discardDrafts()
    return true
  }
  pendingProjectRoute.value = to
  return false
})

onBeforeRouteUpdate((to) => {
  if (to.params.projectId === route.params.projectId) return true
  if (skipProjectSwitchGuard.value || !hasDirtyDrafts()) {
    discardDrafts()
    return true
  }
  pendingProjectRoute.value = to
  return false
})

// 2. Layout Initialization Callback
const onReady = (event: DockviewReadyEvent) => {
  const dockApi = event.api
  dockviewApi.value = dockApi

  const editorGroup = dockApi.addGroup({ direction: 'right', id: 'editor-group' })
  editorGroupId.value = editorGroup.id

  const leftGroup = dockApi.addEdgeGroup('left', {
    id: 'left-group',
    initialSize: Math.max(220, percentageWidth(18)),
    minimumSize: 180,
  })

  dockApi.addPanel({
    id: 'file-tree',
    component: 'fileTree',
    title: t('explorer'),
    initialWidth: percentageWidth(15),
    position: {
      referenceGroup: leftGroup.id,
    },
  })

  dockApi.addPanel({
    id: 'workspace-welcome',
    component: 'welcome',
    title: t('start'),
    position: { referenceGroup: editorGroup },
  })

  dockApi.addPanel({
    id: 'bindings-json',
    component: 'bindings',
    title: t('bindings'),
    initialWidth: percentageWidth(24),
    position: { referenceGroup: editorGroup, direction: 'right' },
  })
  showOutput(true)
  disposePanelListener?.()
  const listener = dockApi.onDidActivePanelChange(({ panel }) => {
    if (panel?.id.startsWith('editor-') || panel?.id === 'workspace-welcome') {
      selectionStore.activeScriptId = panel.id.startsWith('editor-script-')
        ? panel.id.slice('editor-script-'.length)
        : null
    }
    if (!panel?.id.startsWith('editor-') || panel.id === lastEditorPanel) return
    lastEditorPanel = panel.id
    if (panel.id.startsWith('editor-document-')) dockApi.getPanel('output-console')?.api.close()
    else if (panel.id.startsWith('editor-script-') && !dockApi.getPanel('output-console')) {
      showOutput(true)
    }
  })
  const removalListener = dockApi.onDidRemovePanel((panel) => {
    if (panel.id === `editor-script-${selectionStore.activeScriptId}`)
      selectionStore.activeScriptId = null
  })
  disposePanelListener = () => {
    listener.dispose()
    removalListener.dispose()
  }
  dockApi.getPanel('workspace-welcome')?.api.setActive()
}

watch(
  () => selectionStore.selectionVersion,
  async () => {
    const selected = selectionStore.selectedDocument
    if (!selected) {
      return
    }

    try {
      await openFileInEditor(selected)
    } catch (error) {
      console.error('Failed while handling file selection:', error)
    }
  },
)

watch(
  () => selectionStore.deletionVersion,
  () => {
    const deletedDocument = selectionStore.deletedDocument
    if (!deletedDocument) {
      return
    }

    documentPreviewStore.remove(deletedDocument.id)
    draftStore.removeDocument(deletedDocument.id)
    documentDraftStore.removeDocument(deletedDocument.id)
    const panelType =
      deletedDocument.kind === 'peel'
        ? 'script'
        : deletedDocument.kind === 'renderConfig'
          ? 'render-config'
          : 'document'
    dockviewApi.value?.getPanel(`editor-${panelType}-${deletedDocument.id}`)?.api.close()
  },
)

watch(
  () =>
    Object.values(files.loaded).map((file) => {
      const id = file.id ?? ''
      return {
        id,
        kind: file.content?.type,
        name: files.metadata(id).name,
        dirty:
          files.metadataDirty(id) ||
          draftStore.draftsById[id]?.dirty ||
          documentDraftStore.getDraft(id)?.dirty,
      }
    }),
  (entries) => {
    for (const file of entries) {
      const kind =
        file.kind === 'script'
          ? 'script'
          : file.kind === 'render-config'
            ? 'render-config'
            : 'document'
      dockviewApi.value
        ?.getPanel(`editor-${kind}-${file.id}`)
        ?.api.setTitle(`${file.name}${file.dirty ? ' ●' : ''}`)
    }
  },
  { deep: true },
)

// 3. Dynamic Action: Open or Switch Editor Tabs Programmatically
watch(
  () => selectionStore.reloadVersion,
  async () => {
    const file = selectionStore.reloadedDocument
    const projectId = projectStore.activeProject?.projectIdApi?.id
    if (!file || !projectId) return
    try {
      const loaded = await files.load(projectId, file.id, true)
      documentPreviewStore.remove(file.id)
      draftStore.removeDocument(file.id)
      documentDraftStore.removeDocument(file.id)
      const kind =
        file.kind === 'peel'
          ? 'script'
          : file.kind === 'renderConfig'
            ? 'render-config'
            : 'document'
      dockviewApi.value?.getPanel(`editor-${kind}-${file.id}`)?.api.close()
      await openFileInEditor({ ...file, name: loaded.name ?? file.name })
    } catch (error) {
      window.alert(error instanceof Error ? error.message : t('theFileCouldNotBeReloaded'))
    }
  },
)

function editorTitle(file: PeelWorkspaceDocument): string {
  const dirty =
    files.metadataDirty(file.id) ||
    draftStore.draftsById[file.id]?.dirty ||
    documentDraftStore.getDraft(file.id)?.dirty
  return `${files.metadata(file.id).name || file.name}${dirty ? ' ●' : ''}`
}
async function openFileInEditor(file: PeelWorkspaceDocument) {
  if (!dockviewApi.value) return

  const panelId = `editor-${file.kind === 'peel' ? 'script' : file.kind === 'renderConfig' ? 'render-config' : 'document'}-${file.id}`
  const existingPanel = dockviewApi.value.getPanel(panelId)

  if (existingPanel) {
    existingPanel.api.setTitle(editorTitle(file))
    existingPanel.api.setActive()
    return
  }

  const pendingKey = `${file.kind}-${file.id}`
  const inFlightOpen = pendingOpenById.get(pendingKey)
  if (inFlightOpen) {
    await inFlightOpen
    const panelAfterOpen = dockviewApi.value?.getPanel(panelId)
    panelAfterOpen?.api.setActive()
    return
  }

  const openPromise = (async () => {
    if (file.kind === 'document') {
      let draft = documentDraftStore.getDraft(file.id)
      if (!draft) {
        const projectId = projectStore.activeProject?.projectIdApi?.id
        if (!projectId) return
        const loadedFile = await files.load(projectId, file.id)
        if (loadedFile.content?.type !== 'document') throw new Error(t('unexpectedFileType'))
        const document = loadedFile.content
        draft = {
          name: loadedFile.name ?? file.name,
          document: document.document,
          renderConfigurationId: document.renderConfigurationId ?? '',
          renderConfigurations: (projectStore.activeProject?.renderConfigurations ?? []).map(
            (config) => ({
              id: config.id ?? '',
              name: config.name ?? '',
            }),
          ),
          dirty: false,
        } satisfies DocumentDraft
        documentDraftStore.setDraft(file.id, draft)
      }

      const editorGroup = dockviewApi.value?.groups.find(
        (group) => group.id === editorGroupId.value,
      )
      const targetGroup =
        editorGroup || dockviewApi.value?.activeGroup || dockviewApi.value?.groups[0]
      dockviewApi.value?.addPanel({
        id: panelId,
        component: 'documentEditor',
        title: editorTitle(file),
        params: { documentId: file.id, draft },
        ...(targetGroup ? { position: { referenceGroup: targetGroup } } : {}),
      })
      return
    }

    let content = draftStore.getDraft(file.id)

    if (content === undefined) {
      const projectId = projectStore.activeProject?.projectIdApi?.id
      if (!projectId) return
      const loadedFile = await files.load(projectId, file.id)
      if (file.kind === 'peel' && loadedFile.content?.type === 'script') {
        content = loadedFile.content.source ?? ''
      } else if (file.kind === 'renderConfig' && loadedFile.content?.type === 'render-config') {
        const { renderConfigurations, namedOverrides } = loadedFile.content
        content = JSON.stringify({ renderConfigurations, namedOverrides }, null, 2)
      } else throw new Error(t('unexpectedFileType'))
      draftStore.markLoaded(file.id, content)
    }

    const editorGroup = dockviewApi.value?.groups.find((group) => group.id === editorGroupId.value)
    const targetGroup =
      editorGroup || dockviewApi.value?.activeGroup || dockviewApi.value?.groups[0]

    dockviewApi.value?.addPanel({
      id: panelId,
      component: 'editor',
      title: editorTitle(file),
      params: {
        filename: file.name,
        content,
        documentId: file.id,
        documentKind: file.kind,
      },
      ...(targetGroup
        ? {
            position: {
              referenceGroup: targetGroup,
            },
          }
        : {}),
    })
  })()

  pendingOpenById.set(pendingKey, openPromise)

  try {
    await openPromise
  } finally {
    pendingOpenById.delete(pendingKey)
  }
}
</script>

<template>
  <div class="app-layout" @keydown.capture="workspaceShortcut">
    <div v-if="projectStatus !== 'ready'" class="project-status">
      <p v-if="projectStatus === 'loading'" role="status">{{ t('loadingProject') }}</p>
      <template v-else>
        <h1>{{ t('projectUnavailableTitle') }}</h1>
        <p role="alert">
          {{ t(projectStatus === 'unavailable' ? 'projectUnavailable' : 'projectLoadFailed') }}
        </p>
        <div class="project-status-actions">
          <button v-if="projectStatus === 'error'" @click="loadProject">{{ t('tryAgain') }}</button>
          <RouterLink to="/">{{ t('projects') }}</RouterLink>
        </div>
      </template>
    </div>
    <template v-else>
      <div v-if="projectStore.isReadOnly" class="archive-banner" role="status">
        {{ t('archivedProjectReadOnlyExistingResultsCanStillBe')
        }}<RouterLink :to="`/projects/${route.params.projectId}/settings`">{{
          t('projectSettings')
        }}</RouterLink>
      </div>
      <TutorialPanel
        v-if="
          !projectStore.isReadOnly &&
          projectStore.activeProject?.projectIdApi?.id === route.params.projectId
        "
        :key="String(route.params.projectId)"
        :project-id="String(route.params.projectId)"
      />
      <DockviewVue
        :key="String(route.params.projectId)"
        class="dockview-root"
        :theme="workspaceTheme"
        :components="components"
        @ready="onReady"
      />
    </template>
    <div v-if="pendingProjectRoute" class="switch-dialog-backdrop">
      <section
        class="switch-dialog"
        role="alertdialog"
        aria-modal="true"
        aria-labelledby="switch-project-title"
      >
        <h2 id="switch-project-title">{{ t('unsavedChanges') }}</h2>
        <p>{{ t('saveYourChangesBeforeSwitchingProjects') }}</p>
        <p v-if="switchError" role="alert">{{ switchError }}</p>
        <div>
          <button @click="saveAndSwitch">{{ t('saveAndSwitch') }}</button>
          <button @click="discardAndSwitch">{{ t('discardAndSwitch') }}</button>
          <button @click="pendingProjectRoute = null">{{ t('cancel') }}</button>
        </div>
      </section>
    </div>
  </div>
</template>

<style>
.app-layout {
  flex-direction: column;
  height: calc(100dvh - var(--app-header-height));
  width: 100%;
  display: flex;
  min-height: 0;
  min-width: 0;
}
.archive-banner {
  padding: 10px 18px;
  color: var(--peel-muted);
  background: var(--peel-surface);
  border-bottom: 1px solid var(--peel-border);
}
.project-status {
  margin: auto;
  padding: 24px;
  max-width: 520px;
  text-align: center;
}
.project-status-actions {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16px;
}

.dockview-root {
  flex: 1;
  width: 100%;
  height: 100%;
  min-height: 0;
  min-width: 0;
}

/* Optional Dockview Theme Customizations */
.dockview-theme-abyss.dockview-theme-peel {
  --dv-background-color: var(--peel-border);
  --dv-group-view-background-color: var(--peel-background);
  --dv-tabs-and-actions-container-background-color: var(--peel-surface);
  --dv-tabs-and-actions-container-height: 44px;
  --dv-tabs-and-actions-container-font-size: 13px;
  --dv-activegroup-visiblepanel-tab-background-color: var(--peel-background);
  --dv-activegroup-hiddenpanel-tab-background-color: var(--peel-surface);
  --dv-inactivegroup-visiblepanel-tab-background-color: var(--peel-background);
  --dv-inactivegroup-hiddenpanel-tab-background-color: var(--peel-surface);
  --dv-activegroup-visiblepanel-tab-color: var(--peel-text);
  --dv-activegroup-hiddenpanel-tab-color: var(--peel-muted);
  --dv-inactivegroup-visiblepanel-tab-color: var(--peel-text);
  --dv-inactivegroup-hiddenpanel-tab-color: var(--peel-muted);
  --dv-tab-divider-color: var(--peel-border);
  --dv-separator-border: var(--peel-border);
  --dv-active-sash-color: var(--peel-accent);
  --dv-drag-over-background-color: #ffcf3220;
  --dv-drag-over-border: 1px solid var(--peel-accent);
  --dv-icon-hover-background-color: var(--peel-raised);
}
.dockview-theme-peel .dv-tab.dv-active-tab {
  box-shadow: inset 0 -2px var(--peel-accent);
}
.dockview-theme-peel .dv-tab {
  padding-inline: 14px;
}
.dockview-theme-peel .dv-groupview {
  border-radius: 0;
}

.switch-dialog-backdrop {
  position: fixed;
  inset: 0;
  z-index: 100;
  display: grid;
  place-items: center;
  background: rgba(0, 0, 0, 0.5);
}
.switch-dialog {
  width: min(420px, calc(100vw - 32px));
  padding: 24px;
  border: 1px solid var(--peel-border);
  border-radius: 12px;
  background: var(--peel-surface);
  color: var(--peel-text);
}
.switch-dialog h2,
.switch-dialog p {
  margin: 0 0 12px;
}
.switch-dialog div {
  display: flex;
  gap: 8px;
  justify-content: flex-end;
}
.switch-dialog button {
  padding: 6px 10px;
  border: 1px solid #3c3c3c;
  background: #333;
  color: inherit;
  cursor: pointer;
}
</style>
