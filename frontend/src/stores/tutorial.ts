import { defineStore } from 'pinia'
import { ref, watch } from 'vue'
import { useAuthStore } from './auth'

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
  finished?: boolean
}

export const useTutorialStore = defineStore('tutorial', () => {
  const auth = useAuthStore()
  const progress = ref<Progress>()
  const temporary = ref(false)
  const key = () => 'peel.jahreszins.v1.' + auth.userId

  watch(
    () => auth.userId,
    (user) => {
      progress.value = undefined
      temporary.value = false
      if (!user) return
      try {
        const saved = JSON.parse(localStorage.getItem(key()) ?? 'null')
        if (
          typeof saved?.project === 'string' &&
          Array.isArray(saved.runs) &&
          Array.isArray(saved.previews)
        )
          progress.value = saved
      } catch {
        temporary.value = true
      }
    },
    { immediate: true, flush: 'sync' },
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
    { deep: true },
  )

  function begin(project: string) {
    progress.value = { project, paused: false, runs: [], previews: [], answered: false }
  }
  function resume() {
    if (progress.value) progress.value.paused = false
  }
  return { progress, temporary, begin, resume }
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
