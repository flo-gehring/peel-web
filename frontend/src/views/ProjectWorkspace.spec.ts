import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { DockviewVue, type DockviewReadyEvent } from 'dockview-vue'
import ProjectView from './ProjectView.vue'
import { useWorkspaceSelectionStore } from '@/stores/workspaceSelection'
import { useProjectFileStore } from '@/stores/projectFiles'
import { useRunBindingsStore } from '@/stores/runBindings'
import { setLocale } from '@/i18n'
const testDocument = {
  type: 'doc',
  content: [{ type: 'paragraph', content: [{ type: 'text', text: 'Test' }] }],
}

vi.mock('@/adapter/monacoEditor', () => ({
  default: { template: '<div class="test-monaco" />' },
}))
vi.mock('@/adapter/client', () => ({
  api: {
    GET: vi.fn(async (path: string, options?: { params?: { path?: { fileId?: string } } }) => ({
      data:
        path === '/api/projects/{projectId}/files/{fileId}'
          ? options?.params?.path?.fileId === 'document-1'
            ? {
                id: 'document-1',
                projectId: { id: 'invoices' },
                version: 0,
                name: 'Invoice',
                content: {
                  type: 'document',
                  document: testDocument,
                  renderConfigurationId: 'config',
                },
              }
            : {
                id: 'script-1',
                projectId: { id: 'invoices' },
                version: 0,
                name: 'Customer',
                content: { type: 'script', source: 'customer', expectedBindings: [] },
              }
          : path === '/api/projects/{projectId}/files'
            ? [{ id: 'script-1', name: 'Customer', type: 'script', version: 0 }]
            : {
                projectIdApi: { id: 'invoices' },
                name: 'Invoices',
                scripts: [{ id: 'script-1', name: 'Customer' }],
              },
    })),
  },
}))

let wrapper: VueWrapper
afterEach(() => {
  wrapper?.unmount()
  setLocale('en')
})

describe('Dockview workspace integration', () => {
  it('initializes the real layout and opens explorer files in the editor group', async () => {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: '/projects/:projectId', component: ProjectView }],
    })
    await router.push('/projects/invoices')
    const pinia = createPinia()
    wrapper = mount(ProjectView, {
      attachTo: document.body,
      global: { plugins: [pinia, router] },
    })
    await flushPromises()
    const ready = wrapper
      .findComponent(DockviewVue)
      .emitted('ready')?.[0]?.[0] as DockviewReadyEvent
    const dock = ready.api
    expect(dock.panels.map((panel) => panel.id)).toEqual(
      expect.arrayContaining(['workspace-welcome', 'file-tree', 'bindings-json', 'output-console']),
    )
    expect(dock.getPanel('bindings-json')?.group.id).not.toBe('editor-group')
    const bindingsGroup = dock.getPanel('bindings-json')!.group
    expect(dock.getPanel('output-console')?.group.id).toBe(bindingsGroup.id)
    expect(bindingsGroup.activePanel?.id).toBe('bindings-json')
    setLocale('de')
    await flushPromises()
    expect(dock.getPanel('file-tree')?.api.title).toBe('Explorer')
    expect(dock.getPanel('output-console')?.api.title).toBe('Ausgabe')
    setLocale('en')
    await flushPromises()
    expect(dock.getPanel('output-console')?.api.title).toBe('Output')
    expect(wrapper.find('.dockview-theme-peel').exists()).toBe(true)
    await wrapper.get('.file-name').trigger('click')
    await flushPromises()
    expect(dock.getPanel('editor-script-script-1')?.group.id).toBe('editor-group')
    expect(wrapper.text()).toContain('Run')
    expect(dock.getPanel('bindings-json')).toBeDefined()
    expect(dock.getPanel('output-console')).toBeDefined()
    const selection = useWorkspaceSelectionStore(pinia)
    const files = useProjectFileStore(pinia)
    const bindings = useRunBindingsStore(pinia)
    await wrapper.get('[title="File settings"]').trigger('click')
    expect(wrapper.find('.file-settings input').exists()).toBe(true)
    expect(wrapper.find('.script-bindings').exists()).toBe(false)
    await wrapper.get('[title="Expected bindings"]').trigger('click')
    const expectedPanel = wrapper.get('aside[aria-label="Expected bindings"]')
    expect(expectedPanel.find('#file-name-script-1').exists()).toBe(false)
    await expectedPanel.get('[title="Add input"]').trigger('click')
    await expectedPanel.get('input').setValue('draftInput')
    expect(files.expectedBindings('script-1')[0]?.name).toBe('draftInput')
    expect(files.metadataDirty('script-1')).toBe(true)
    await expectedPanel.get('[title="Close expected bindings"]').trigger('click')
    await wrapper.get('[title="Expected bindings"]').trigger('click')
    expect(wrapper.get<HTMLInputElement>('.script-bindings input').element.value).toBe('draftInput')
    expect(dock.getPanel('bindings-json')).toBeDefined()
    await wrapper.get('[title="Close expected bindings"]').trigger('click')
    files.setExpectedBindings('script-1', [
      { name: 'a', description: '' },
      { name: 'b', description: '' },
    ])
    bindings.setRawJson('{"a":1,"c":2}')
    dock.getPanel('bindings-json')?.api.setActive()
    await flushPromises()
    expect(selection.activeScriptId).toBe('script-1')
    await wrapper.get('.fill-bindings').trigger('click')
    expect(bindings.parseBindings()).toEqual({ a: 1, c: 2, b: 0 })
    expect(wrapper.get('.fill-bindings').attributes('title')).toContain('Existing values')
    bindings.setRawJson('{"unfinished":')
    await flushPromises()
    expect(wrapper.get('.fill-bindings').attributes('disabled')).toBeDefined()
    bindings.setRawJson('{}')
    selection.selectDocument({ kind: 'document', id: 'document-1', name: 'Invoice', icon: 'DOC' })
    await flushPromises()
    expect(dock.getPanel('editor-document-document-1')).toBeDefined()
    expect(dock.getPanel('output-console')).toBeUndefined()
    expect(selection.activeScriptId).toBeNull()
    expect(wrapper.get('.fill-bindings').attributes('disabled')).toBeDefined()
    expect(wrapper.findAll('.file-toolbar').length).toBeGreaterThan(0)
    selection.requestOutput()
    await flushPromises()
    expect(dock.getPanel('output-console')?.group.id).toBe(bindingsGroup.id)
    expect(bindingsGroup.activePanel?.id).toBe('output-console')
    dock.getPanel('editor-script-script-1')?.api.setActive()
    dock.getPanel('editor-document-document-1')?.api.setActive()
    await flushPromises()
    expect(dock.getPanel('output-console')).toBeUndefined()
    dock.getPanel('editor-script-script-1')?.api.setActive()
    expect(dock.getPanel('output-console')?.group.id).toBe(bindingsGroup.id)
    expect(dock.activePanel?.id).toBe('editor-script-script-1')
    dock.getPanel('bindings-json')?.api.setActive()
    dock.getPanel('editor-script-script-1')?.api.close()
    await flushPromises()
    expect(selection.activeScriptId).toBeNull()
    expect(wrapper.get('.fill-bindings').attributes('disabled')).toBeDefined()
  })
})
