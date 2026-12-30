import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { t } from '@/i18n'
import { useAuthStore } from '@/stores/auth'
import { PersonalScriptError, usePersonalScriptsStore } from '@/stores/personalScripts'
import { blankDraft, copyDraft } from '@/playground/scriptDraft'
import { examples } from '@/playground/examples'

export function usePersonalPlayground() {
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
  return {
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
  }
}
