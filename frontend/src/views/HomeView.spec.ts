import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { api } from '@/adapter/client'
import { useAuthStore } from '@/stores/auth'
import HomeView from './HomeView.vue'
import { useTutorialStore } from '@/stores/tutorial'
import type { components } from '@/types/api'

vi.mock('@/adapter/client', () => ({ api: { GET: vi.fn(), POST: vi.fn(), PUT: vi.fn() } }))

const client = vi.mocked(api)
let wrapper: VueWrapper
let tutorialState: components['schemas']['TutorialState']

async function openHome(path = '/') {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', name: 'home', component: HomeView },
      { path: '/integrations', name: 'integrations', component: { template: '<div />' } },
      { path: '/projects/:projectId', name: 'project', component: { template: '<div />' } },
    ],
  })
  await router.push(path)
  wrapper = mount(HomeView, {
    attachTo: document.body,
    global: { plugins: [router], stubs: { ReceivedInvitations: true } },
  })
  await flushPromises()
  return router
}

beforeEach(() => {
  setActivePinia(createPinia())
  useAuthStore().userId = 'alice'
  vi.resetAllMocks()
  tutorialState = { status: 'NOT_STARTED' }
  client.GET.mockImplementation(
    async (path) =>
      ({
        data:
          path === '/api/me/tutorial'
            ? tutorialState
            : [{ name: 'Invoices', projectIdApi: { id: 'invoices' }, state: 'ACTIVE' }],
      }) as never,
  )
})
afterEach(() => {
  wrapper?.unmount()
  localStorage.clear()
})

describe('Project start page', () => {
  it('only starts the tutorial after successfully creating the practice project', async () => {
    const tutorial = useTutorialStore()
    const router = await openHome()
    await wrapper.get('.tutorial-entry button').trigger('click')
    client.PUT.mockRejectedValueOnce(new Error('Offline'))
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(tutorial.progress).toBeUndefined()
    expect(tutorial.state?.status).toBe('NOT_STARTED')
    client.PUT.mockResolvedValueOnce({
      data: { status: 'IN_PROGRESS', projectId: 'practice' },
    } as never)
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(tutorial.progress?.project).toBe('practice')
    expect(router.currentRoute.value.fullPath).toBe('/projects/practice')
    expect(client.PUT).toHaveBeenLastCalledWith('/api/me/tutorial/start', {
      body: { name: 'My first interest statement' },
    })
    expect(client.POST).not.toHaveBeenCalled()
  })

  it('only offers to continue in the tutorial project when the account has started', async () => {
    tutorialState = { status: 'IN_PROGRESS', projectId: 'invoices' }
    const router = await openHome()
    const action = wrapper.get('.tutorial-entry button')
    expect(action.text()).toContain('Continue in “Invoices”')
    expect(wrapper.text()).not.toContain('Start tutorial')
    await action.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/projects/invoices')
  })

  it('hides the tutorial when its project has been deleted', async () => {
    tutorialState = { status: 'IN_PROGRESS', projectId: 'practice' }
    await openHome()
    expect(wrapper.find('.tutorial-entry').exists()).toBe(false)
    expect(wrapper.get('.project-row').text()).toContain('Invoices')
  })

  it('hides the completed tutorial even when its project still exists', async () => {
    tutorialState = { status: 'COMPLETED', projectId: 'invoices' }
    await openHome()
    expect(wrapper.find('.tutorial-entry').exists()).toBe(false)
  })

  it('keeps Start hidden until the account status can be loaded', async () => {
    client.GET.mockRejectedValueOnce(new Error('Offline'))
    await openHome()
    expect(wrapper.text()).not.toContain('Start tutorial')
    expect(wrapper.get('[role="alert"]').text()).toContain('Could not load the tutorial status')
    await wrapper.get('.tutorial-entry button').trigger('click')
    await flushPromises()
    expect(wrapper.get('.tutorial-entry button').text()).toBe('Start tutorial')
  })

  it('opens creation inline, focuses the name, and cancels back to the project list', async () => {
    await openHome()
    const newProject = wrapper.get('button[aria-controls="new-project-form"]')
    await newProject.trigger('click')
    expect(document.activeElement).toBe(wrapper.get('input').element)
    expect(wrapper.get('.project-collection').find('form').exists()).toBe(true)
    expect(wrapper.get('.project-row').text()).toContain('Invoices')
    await wrapper.get('input').setValue('Draft name')
    await wrapper.get('input').trigger('keydown', { key: 'Escape' })
    expect(wrapper.find('form').exists()).toBe(false)
    expect(document.activeElement).toBe(newProject.element)
    expect(client.POST).not.toHaveBeenCalled()
  })

  it('submits a trimmed name once and opens the returned project', async () => {
    const router = await openHome()
    client.POST.mockResolvedValue({
      data: { name: 'Labels', projectIdApi: { id: 'labels' } },
    } as never)
    await wrapper.get('button[aria-controls]').trigger('click')
    await wrapper.get('input').setValue('  Labels  ')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(client.POST).toHaveBeenCalledTimes(1)
    expect(client.POST).toHaveBeenCalledWith('/api/projects/{projectId}', {
      params: { path: { projectId: 'Labels' } },
    })
    expect(router.currentRoute.value.fullPath).toBe('/projects/labels')
  })

  it('keeps creation and existing projects visible when creation fails', async () => {
    await openHome()
    client.POST.mockRejectedValue(new Error('Offline'))
    await wrapper.get('button[aria-controls]').trigger('click')
    await wrapper.get('input').setValue('Labels')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('could not be created')
    expect(wrapper.get<HTMLInputElement>('input').element.value).toBe('Labels')
    expect(wrapper.get('.project-row').text()).toContain('Invoices')
    expect(wrapper.get('button[type="submit"]').attributes('disabled')).toBeUndefined()
  })

  it('opens the existing creation form from integrations and returns with the new project ID', async () => {
    const router = await openHome('/?create=api-token')
    expect(document.activeElement).toBe(wrapper.get('input').element)
    client.POST.mockResolvedValue({
      data: { name: 'Labels', projectIdApi: { id: 'labels' } },
    } as never)
    await wrapper.get('input').setValue('Labels')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/integrations?project=labels')
  })

  it('returns to integrations without creating a project on cancellation', async () => {
    const router = await openHome('/?create=api-token')
    await wrapper.get('input').trigger('keydown', { key: 'Escape' })
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/integrations')
    expect(client.POST).not.toHaveBeenCalled()
  })
})
