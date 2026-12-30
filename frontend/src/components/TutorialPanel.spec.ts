import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { nextTick } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { useTutorialStore, correctResult, referencesScript } from '@/stores/tutorial'
import { useProjectFileStore } from '@/stores/projectFiles'
import { useDocumentDraftStore } from '@/stores/documentDrafts'
import { useDocumentPreviewStore } from '@/stores/documentPreview'
import { useRunBindingsStore } from '@/stores/runBindings'
import { useRunOutputStore } from '@/stores/runOutput'
import TutorialPanel from './TutorialPanel.vue'
import { t } from '@/i18n'
import { api } from '@/adapter/client'

beforeEach(async () => {
  localStorage.clear()
  setActivePinia(createPinia())
  useAuthStore().userId = 'alice'
  vi.spyOn(api, 'GET').mockResolvedValue({
    data: { status: 'IN_PROGRESS', projectId: 'project' },
  } as never)
  await useTutorialStore().load()
})
afterEach(() => vi.restoreAllMocks())

it('marks the current step as the script, expected inputs and bindings are saved', async () => {
  const wrapper = mount(TutorialPanel, { props: { projectId: 'project' } })
  const current = () => wrapper.get('[aria-current="step"]').text()
  const files = useProjectFileStore()
  expect(current()).toBe('● Script')
  const content = {
    type: 'script' as const,
    source: 'kapital * zinssatz / 100;',
    expectedBindings: [],
  }
  files.loaded.s = { id: 's', projectId: { id: 'project' }, version: 1, content }
  await nextTick()
  expect(current()).toBe('● Expected bindings')
  const expectedBindings = ['kapital', 'zinssatz'].map((name) => ({ name, description: '' }))
  files.loaded.s = { ...files.loaded.s, version: 2, content: { ...content, expectedBindings } }
  await nextTick()
  expect(current()).toBe('● Bindings')
  useRunBindingsStore().setRawJson('{"kapital":1000,"zinssatz":5}')
  await nextTick()
  expect(current()).toBe('● Run')
  wrapper.unmount()
})

it('restores the local pause for the account and project returned by the server', async () => {
  const store = useTutorialStore()
  store.progress!.paused = true
  store.progress!.answered = true
  await nextTick()
  useAuthStore().userId = null
  expect(store.progress).toBeUndefined()
  useAuthStore().userId = 'bob'
  expect(store.progress).toBeUndefined()
  useAuthStore().userId = 'alice'
  await store.load()
  expect(store.progress?.paused).toBe(true)
  useAuthStore().userId = 'bob'
  vi.mocked(api.GET).mockResolvedValueOnce({
    data: { status: 'IN_PROGRESS', projectId: 'new' },
  } as never)
  await store.load()
  expect(store.progress?.answered).toBe(false)
})

it('restores saved IDs after a reload and drops progress for missing files', async () => {
  Object.assign(useTutorialStore().progress!, {
    script: 's',
    scriptVersion: 1,
    document: 'd',
    documentVersion: 1,
    runs: [5],
    previews: [5],
  })
  await nextTick()
  setActivePinia(createPinia())
  useAuthStore().userId = 'alice'
  const files = useProjectFileStore()
  vi.spyOn(files, 'list').mockResolvedValue([{ id: 's' }])
  vi.spyOn(files, 'load').mockImplementation(async () => {
    const file = {
      id: 's',
      projectId: { id: 'project' },
      version: 1,
      content: {
        type: 'script' as const,
        source: 'kapital * zinssatz / 100;',
        expectedBindings: ['kapital', 'zinssatz'].map((name) => ({ name, description: '' })),
      },
    }
    files.loaded.s = file
    return file
  })
  const wrapper = mount(TutorialPanel, { props: { projectId: 'project' } })
  await flushPromises()
  expect(files.load).toHaveBeenCalledWith('project', 's')
  expect(useTutorialStore().progress?.runs).toEqual([5])
  expect(useTutorialStore().progress?.previews).toEqual([])
  expect(wrapper.text()).toContain(t('tutorialDocument'))
  wrapper.unmount()
})

it('rejects text results, incorrect amounts and unrelated links', () => {
  expect(correctResult({ type: 'text', value: '50' }, 5)).toBe(false)
  expect(correctResult({ type: 'integer', value: 50 }, 3)).toBe(false)
  expect(correctResult({ type: 'decimal', value: '30.00' }, 3)).toBe(true)
  const attrs = { scope: 'script', scriptId: 's', mode: 'result' }
  const document = { content: [{ type: 'peelCalculation', attrs }] }
  expect(referencesScript(document, 's')).toBe(false)
  attrs.mode = 'detailed'
  expect(referencesScript(document, 'other')).toBe(false)
})

it('requires both runs and matching previews, then invalidates changed versions', async () => {
  const wrapper = mount(TutorialPanel, { props: { projectId: 'project' } })
  const store = useTutorialStore()
  const files = useProjectFileStore()
  const source = 'kapital * zinssatz / 100;'
  const names = ['kapital', 'zinssatz']
  const projectId = { id: 'project' }
  const document = {
    type: 'doc',
    content: [
      {
        type: 'peelCalculation',
        attrs: { scope: 'script', scriptId: 's', block: '', mode: 'detailed' },
      },
    ],
  }
  files.loaded.s = {
    id: 's',
    name: 'Annual interest',
    projectId,
    version: 1,
    content: {
      type: 'script',
      source,
      expectedBindings: names.map((name) => ({ name, description: '' })),
    },
  }
  files.loaded.d = { id: 'd', projectId, version: 1, content: { type: 'document', document } }
  useDocumentDraftStore().setDraft('d', {
    name: 'doc',
    document,
    renderConfigurationId: '',
    renderConfigurations: [],
    dirty: false,
  })
  await nextTick()
  const output = useRunOutputStore()
  const bindings = useRunBindingsStore()
  const previews = useDocumentPreviewStore()
  vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:pdf')
  vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
  for (const rate of [5, 3]) {
    const values = { kapital: 1000, zinssatz: rate }
    bindings.setRawJson(JSON.stringify(values))
    output.startRun({
      panelId: 'editor-script-s',
      script: source,
      name: 'test',
      bindings: values,
      expectedNames: names,
    })
    output.setRunSuccess({ result: { type: 'integer', value: rate * 10 } })
    await nextTick()
    const signature = JSON.stringify({ document, config: '', bindings: bindings.rawJson })
    const stale = previews.start('d', 'doc', signature)
    bindings.setRawJson('{}')
    previews.setPreview('d', stale, 'YQ==')
    await nextTick()
    expect(store.progress?.previews).not.toContain(rate)
    bindings.setRawJson(JSON.stringify(values))
    const id = previews.start('d', 'doc', signature)
    await nextTick()
    previews.setPreview('d', id, 'YQ==')
    await nextTick()
    expect(store.progress?.previews).toContain(rate)
  }
  expect(wrapper.text()).toContain(t('tutorialQuiz'))
  store.progress!.runs = [5]
  await nextTick()
  expect(wrapper.text()).toContain(t('tutorialBackToScript', { name: 'Annual interest' }))
  expect(wrapper.text()).toContain(t('tutorialCompare'))
  store.progress!.runs.push(3)
  await nextTick()
  files.loaded.s = { ...files.loaded.s, version: 2 }
  await nextTick()
  expect(store.progress?.previews).toEqual([])
  expect(store.progress?.answered).toBe(false)
  Object.assign(store.progress!, { runs: [5, 3], previews: [5, 3] })
  await nextTick()
  const completed = { status: 'COMPLETED', projectId: 'project' }
  const save = vi
    .spyOn(api, 'PUT')
    .mockRejectedValueOnce(new Error('Offline'))
    .mockResolvedValueOnce({ data: completed } as never)
  await wrapper
    .findAll('button')
    .find((button) => button.text() === t('tutorialResult'))!
    .trigger('click')
  expect(save).not.toHaveBeenCalled()
  await wrapper
    .findAll('button')
    .find((button) => button.text() === t('tutorialFormula'))!
    .trigger('click')
  await flushPromises()
  expect(save).toHaveBeenCalledTimes(1)
  expect(wrapper.get('[role="alert"]').text()).toBe(t('tutorialCompleteFailed'))
  expect(store.state?.status).toBe('IN_PROGRESS')
  await wrapper.get('button.finish').trigger('click')
  await flushPromises()
  expect(save).toHaveBeenLastCalledWith('/api/me/tutorial/{projectId}/complete', {
    params: { path: { projectId: 'project' } },
  })
  expect(wrapper.find('button.finish').exists()).toBe(false)
  expect(wrapper.get('[role="status"]').text()).toContain(t('tutorialCongratulations'))
  expect(wrapper.get('a').attributes('download')).toBeDefined()
  wrapper.unmount()
  setActivePinia(createPinia())
  useAuthStore().userId = 'alice'
  vi.mocked(api.GET).mockResolvedValueOnce({ data: completed } as never)
  const reopened = mount(TutorialPanel, { props: { projectId: 'project' } })
  await flushPromises()
  expect(useTutorialStore().state?.status).toBe('COMPLETED')
  expect(reopened.find('.guide').exists()).toBe(false)
  reopened.unmount()
})
