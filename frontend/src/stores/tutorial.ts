import { defineStore } from 'pinia'
import { ref, watch } from 'vue'
import { api } from '@/adapter/client'
import { t } from '@/i18n'
import type { components } from '@/types/api'
import { useAuthStore } from './auth'

type TutorialState = components['schemas']['TutorialState']

type Progress = {
  project: string
  paused: boolean
  script?: string
  document?: string
  scriptVersion?: number
  documentVersion?: number
  runs: number[]
  previews: number[]
  answered: boolean
}

export const useTutorialStore = defineStore('tutorial', () => {
  const auth = useAuthStore()
  const state = ref<TutorialState>()
  const progress = ref<Progress>()
  const temporary = ref(false)
  const key = () => 'peel.jahreszins.v1.' + auth.userId
  let accountVersion = 0

  watch(
    () => auth.userId,
    () => {
      accountVersion++
      state.value = undefined
      progress.value = undefined
      temporary.value = false
    },
    { flush: 'sync' },
  )

  watch(
    progress,
    (value) => {
      if (!value || !auth.userId) return
      try {
        localStorage.setItem(key(), JSON.stringify(value))
      } catch {
        temporary.value = true
      }
    },
    { deep: true, flush: 'sync' },
  )

  function applyState(value: TutorialState, version: number) {
    if (version !== accountVersion) throw new Error(t('tutorialStatusUnavailable'))
    if (state.value?.status === 'COMPLETED') return state.value
    if (state.value?.status === 'IN_PROGRESS' && value.status === 'NOT_STARTED') return state.value
    state.value = value
    const project = value.projectId
    if (value.status !== 'IN_PROGRESS' || !project) {
      progress.value = undefined
      return value
    }
    if (progress.value?.project === project) return value
    try {
      const saved = JSON.parse(localStorage.getItem(key()) ?? 'null')
      if (
        saved?.project === project &&
        Array.isArray(saved.runs) &&
        Array.isArray(saved.previews)
      ) {
        progress.value = saved
        return value
      }
    } catch {
      temporary.value = true
    }
    progress.value = { project, paused: false, runs: [], previews: [], answered: false }
    return value
  }

  async function load() {
    const version = accountVersion
    const { data, error } = await api.GET('/api/me/tutorial')
    if (error || !data) throw new Error(t('tutorialStatusUnavailable'))
    return applyState(data, version)
  }

  async function start(name: string) {
    const version = accountVersion
    const { data, error } = await api.PUT('/api/me/tutorial/start', { body: { name } })
    if (error || !data) throw new Error(t('tutorialStatusUnavailable'))
    return applyState(data, version)
  }

  async function complete(projectId: string) {
    const version = accountVersion
    const { data, error } = await api.PUT('/api/me/tutorial/{projectId}/complete', {
      params: { path: { projectId } },
    })
    if (error || !data) throw new Error(t('tutorialCompleteFailed'))
    return applyState(data, version)
  }
  function resume() {
    if (progress.value) progress.value.paused = false
  }
  return { state, progress, temporary, load, start, complete, resume }
})

export function exampleRate(bindings: Record<string, unknown>) {
  const rate = bindings.zinssatz
  return bindings.kapital === 1000 && (rate === 5 || rate === 3) ? rate : undefined
}

export function correctResult(result: unknown, rate: number) {
  if (!result || typeof result !== 'object' || !('type' in result) || !('value' in result))
    return false
  const numeric =
    result.type === 'decimal'
      ? Number(result.value)
      : result.type === 'integer' || result.type === 'float'
        ? result.value
        : undefined
  return numeric === rate * 10
}

export function referencesScript(document: unknown, script: string) {
  if (
    !document ||
    typeof document !== 'object' ||
    !('content' in document) ||
    !Array.isArray(document.content)
  )
    return false
  return document.content.some(
    (node) =>
      node?.type === 'peelCalculation' &&
      node.attrs?.scope === 'script' &&
      node.attrs.scriptId === script &&
      !node.attrs.block &&
      node.attrs.mode === 'detailed',
  )
}
