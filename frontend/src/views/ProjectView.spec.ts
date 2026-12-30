import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import ProjectView from './ProjectView.vue'
import { api } from '@/adapter/client'
import { useProjectStore } from '@/stores/projects'
import { useRunBindingsStore } from '@/stores/runBindings'
import { useRunOutputStore } from '@/stores/runOutput'

const { dockviewApi } = vi.hoisted(() => ({
  dockviewApi: {
    onDidActivePanelChange: vi.fn(() => ({ dispose: vi.fn() })),
    onDidRemovePanel: vi.fn(() => ({ dispose: vi.fn() })),
    addGroup: vi.fn(() => ({ id: 'editor-group' })),
    addEdgeGroup: vi.fn(() => ({ id: 'left-group' })),
    addPanel: vi.fn(),
    getPanel: vi.fn(),
    toJSON: vi.fn(() => ({ panels: {} })),
    groups: [],
    activeGroup: undefined,
  },
}))

vi.mock('dockview-vue', async () => {
  const { defineComponent, h, onMounted } = await import('vue')
  return {
    themeAbyss: { name: 'abyss', className: 'dockview-theme-abyss' },
    DockviewVue: defineComponent({
      emits: ['ready'],
      setup(_, { emit }) {
        onMounted(() => emit('ready', { api: dockviewApi }))
        return () => h('div')
      },
    }),
  }
})

vi.mock('@/adapter/client', () => ({
  api: {
    GET: vi.fn(),
    POST: vi.fn(),
    PUT: vi.fn(),
    DELETE: vi.fn(),
  },
}))

describe('ProjectView', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
    vi.mocked(api.GET).mockResolvedValue({
      data: { projectIdApi: { id: 'test-project' } },
    } as never)
  })

  it('starts with explorer, bindings, and output without a demo editor', async () => {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: '/projects/:projectId', component: ProjectView }],
    })
    await router.push('/projects/test-project')
    mount(ProjectView, { global: { plugins: [router] } })
    await flushPromises()

    expect(dockviewApi.addPanel).toHaveBeenCalledWith(expect.objectContaining({ id: 'file-tree' }))
    expect(dockviewApi.addPanel).toHaveBeenCalledWith(
      expect.objectContaining({ id: 'bindings-json' }),
    )
    expect(dockviewApi.addPanel).toHaveBeenCalledWith(
      expect.objectContaining({ id: 'output-console' }),
    )
    expect(dockviewApi.addPanel).toHaveBeenCalledWith(
      expect.objectContaining({ id: 'workspace-welcome' }),
    )
    expect(dockviewApi.addPanel).toHaveBeenCalledWith(
      expect.objectContaining({
        id: 'bindings-json',
        position: expect.objectContaining({ direction: 'right' }),
      }),
    )
    expect(dockviewApi.addPanel).not.toHaveBeenCalledWith(
      expect.objectContaining({ id: 'editor-App.java' }),
    )
  })

  it.each([403, 404])(
    'shows the same unavailable screen for %s without mounting Dockview',
    async (status) => {
      vi.mocked(api.GET).mockResolvedValueOnce({ error: {}, response: { status } } as never)
      const router = createRouter({
        history: createMemoryHistory(),
        routes: [{ path: '/projects/:projectId', component: ProjectView }],
      })
      await router.push('/projects/other-project')
      const wrapper = mount(ProjectView, { global: { plugins: [router] } })
      await flushPromises()
      expect(wrapper.get('[role="alert"]').text()).toContain(
        'not found or you do not have permission',
      )
      expect(wrapper.find('.dockview-root').exists()).toBe(false)
      expect(dockviewApi.addPanel).not.toHaveBeenCalled()
      expect(useProjectStore().activeProject).toBeNull()
      wrapper.unmount()
    },
  )

  it('can retry a network failure', async () => {
    vi.mocked(api.GET).mockRejectedValueOnce(new Error('offline'))
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: '/projects/:projectId', component: ProjectView }],
    })
    await router.push('/projects/test-project')
    const wrapper = mount(ProjectView, { global: { plugins: [router] } })
    await flushPromises()
    expect(wrapper.find('.dockview-root').exists()).toBe(false)
    await wrapper.get('.project-status-actions button').trigger('click')
    await flushPromises()
    expect(wrapper.find('.dockview-root').exists()).toBe(true)
    wrapper.unmount()
  })

  it('clears prior project state and ignores late load results during navigation', async () => {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: '/projects/:projectId', component: ProjectView }],
    })
    await router.push('/projects/test-project')
    const wrapper = mount({ template: '<RouterView />' }, { global: { plugins: [router] } })
    await flushPromises()
    useRunBindingsStore().setRawJson('{"customer":"old"}')
    useRunOutputStore().startRun({ panelId: 'old', name: 'old', script: 'old', bindings: {} })
    let finish!: (data: never) => void
    vi.mocked(api.GET).mockImplementationOnce(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    await router.push('/projects/slow')
    await flushPromises()
    expect(wrapper.get('[role="status"]').text()).toContain('Loading project')
    expect(useRunBindingsStore().rawJson).toBe('{}')
    expect(useRunOutputStore().request).toBeNull()
    vi.mocked(api.GET).mockResolvedValueOnce({ error: {}, response: { status: 403 } } as never)
    await router.push('/projects/denied')
    await flushPromises()
    finish({ data: { projectIdApi: { id: 'slow' } } } as never)
    await flushPromises()
    expect(wrapper.find('.dockview-root').exists()).toBe(false)
    expect(useProjectStore().activeProject).toBeNull()
    wrapper.unmount()
  })
})
