import { t } from '@/i18n'
import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { api } from '@/adapter/client'
import type { components } from '@/types/api'

type ProjectSummary = components['schemas']['ProjectSummary']
type ProjectData = components['schemas']['ProjectData']

export class ProjectLoadError extends Error {
  constructor(readonly status?: number) {
    super(status === 403 || status === 404 ? t('projectUnavailable') : t('projectLoadFailed'))
  }
}

export const useProjectStore = defineStore('projects', () => {
  const projects = ref<ProjectSummary[]>([])
  const activeProject = ref<ProjectData | null>(null)
  const isLoading = ref(false)
  let loadGeneration = 0
  const isReadOnly = computed(
    () => activeProject.value?.state === 'ARCHIVED' || activeProject.value?.state === 'DELETING',
  )

  async function loadProjects(): Promise<void> {
    const { data, error } = await api.GET('/api/projects/list')
    if (error) throw error
    projects.value = data ?? []
  }

  async function loadProject(projectId: string): Promise<ProjectData> {
    const generation = ++loadGeneration
    if (activeProject.value?.projectIdApi?.id !== projectId) activeProject.value = null
    isLoading.value = true
    try {
      const { data, error, response } = await api.GET('/api/projects/{projectId}', {
        params: { path: { projectId } },
      })
      const status = response?.status
      if (generation !== loadGeneration) throw new Error(t('theWorkspaceChanged'))
      if (error || !data) throw new ProjectLoadError(status)
      activeProject.value = data
      return data
    } finally {
      if (generation === loadGeneration) isLoading.value = false
    }
  }

  async function createProject(name: string): Promise<ProjectSummary> {
    const { data, error } = await api.POST('/api/projects/{projectId}', {
      params: { path: { projectId: name } },
    })
    if (error || !data) throw error ?? new Error(t('projectCouldNotBeCreated'))
    projects.value.push(data)
    return data
  }

  function clearActiveProject(): void {
    ++loadGeneration
    activeProject.value = null
    isLoading.value = false
  }

  function clear(): void {
    projects.value = []
    clearActiveProject()
  }

  return {
    isReadOnly,
    projects,
    activeProject,
    isLoading,
    loadProjects,
    loadProject,
    createProject,
    clearActiveProject,
    clear,
  }
})
