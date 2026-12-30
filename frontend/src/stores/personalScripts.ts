import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { api } from '@/adapter/client'
import { apiErrorMessage } from '@/adapter/apiError'
import { blankDraft, copyDraft, type ScriptDraft } from '@/playground/scriptDraft'
import type { components } from '@/types/api'

type Detail = components['schemas']['PersonalScriptDetail']
type Summary = components['schemas']['PersonalScriptSummary']

function state(detail: Detail): ScriptDraft {
  return copyDraft({
    name: detail.name,
    source: detail.source,
    expectedBindings: detail.expectedBindings,
    bindingsJson: detail.bindingsJson,
  })
}

export class PersonalScriptError extends Error {
  readonly code: string | undefined
  constructor(
    readonly status: number,
    error: unknown,
  ) {
    super(apiErrorMessage(error))
    this.code = (error as { error?: { code?: string } } | undefined)?.error?.code
  }
}

export const usePersonalScriptsStore = defineStore('personalScripts', () => {
  const items = ref<Summary[]>([])
  const draft = ref<ScriptDraft | null>(null)
  const baseline = ref<Detail | null>(null)
  const saving = ref(false)
  const dirty = computed(
    () =>
      !!draft.value &&
      JSON.stringify(draft.value) !==
        JSON.stringify(baseline.value ? state(baseline.value) : blankDraft()),
  )
  const activeId = computed(() => baseline.value?.id ?? null)
  const version = computed(() => baseline.value?.version ?? null)
  let generation = 0
  let pendingCreate: { id: string; draft: ScriptDraft } | null = null

  function clearDraft() {
    generation++
    draft.value = null
    baseline.value = null
    pendingCreate = null
    saving.value = false
  }
  function clear() {
    clearDraft()
    items.value = []
  }
  function start(next: ScriptDraft = blankDraft()) {
    clearDraft()
    draft.value = copyDraft(next)
  }
  function assertCurrent(started: number) {
    if (started !== generation) throw new DOMException('Workspace changed', 'AbortError')
  }
  async function list() {
    const started = generation
    const { data, error, response } = await api.GET('/api/me/playground/scripts')
    assertCurrent(started)
    if (!data || error) throw new PersonalScriptError(response.status, error)
    items.value = data
  }
  async function open(id: string) {
    const started = ++generation
    const { data, error, response } = await api.GET('/api/me/playground/scripts/{id}', {
      params: { path: { id } },
    })
    assertCurrent(started)
    if (!data || error) throw new PersonalScriptError(response.status, error)
    baseline.value = data
    draft.value = state(data)
    pendingCreate = null
  }
  function remember(detail: Detail) {
    const { id, name, version, createdAt, updatedAt } = detail
    items.value = [
      { id, name, version, createdAt, updatedAt },
      ...items.value.filter((item) => item.id !== id),
    ]
  }
  async function save(): Promise<Detail | null> {
    if (!draft.value || saving.value) return null
    const started = generation
    const snapshot = copyDraft(draft.value)
    snapshot.name = snapshot.name.trim()
    saving.value = true
    try {
      if (!baseline.value) pendingCreate ??= { id: crypto.randomUUID(), draft: snapshot }
      const submitted = baseline.value ? snapshot : pendingCreate!.draft
      const response = baseline.value
        ? await api.PUT('/api/me/playground/scripts/{id}', {
            params: { path: { id: baseline.value.id } },
            body: { ...submitted, expectedVersion: baseline.value.version },
          })
        : await api.POST('/api/me/playground/scripts', {
            body: { id: pendingCreate!.id, ...submitted },
          })
      assertCurrent(started)
      if (!response.data || response.error) {
        // A definitive validation/conflict response permits a corrected create; an ambiguous network error retains the payload.
        if (!baseline.value && response.response.status >= 400 && response.response.status < 500)
          pendingCreate = null
        throw new PersonalScriptError(response.response.status, response.error)
      }
      const current = draft.value
      const unchanged =
        current &&
        JSON.stringify({ ...current, name: current.name.trim() }) === JSON.stringify(submitted)
      baseline.value = response.data
      if (unchanged) draft.value = state(response.data)
      pendingCreate = null
      remember(response.data)
      return response.data
    } finally {
      if (started === generation) saving.value = false
    }
  }
  async function remove() {
    if (!baseline.value || saving.value) return
    const started = generation
    const { id, version } = baseline.value
    const { error, response } = await api.DELETE('/api/me/playground/scripts/{id}', {
      params: { path: { id }, query: { expectedVersion: version } },
    })
    assertCurrent(started)
    // A lost successful delete response can be retried. Missing and foreign IDs remain indistinguishable.
    if (response.status !== 404 && (!response.ok || error))
      throw new PersonalScriptError(response.status, error)
    items.value = items.value.filter((item) => item.id !== id)
    clearDraft()
  }
  function reset() {
    if (baseline.value) draft.value = state(baseline.value)
    else start()
  }
  return {
    items,
    draft,
    baseline,
    dirty,
    saving,
    activeId,
    version,
    list,
    open,
    start,
    save,
    remove,
    reset,
    clearDraft,
    clear,
  }
})
