import { api } from '@/adapter/client'
import { useAuthStore } from '@/stores/auth'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ApiIntegrationsView from './ApiIntegrationsView.vue'

vi.mock('@/adapter/client', () => ({ api: { GET: vi.fn(), POST: vi.fn(), DELETE: vi.fn() } }))

const client = vi.mocked(api)
const token = {
  id: 'token-id',
  projectId: 'project',
  name: 'CI Agent',
  scopes: ['SCRIPTS_READ', 'SCRIPTS_WRITE'],
  createdAt: '2026-01-01T10:00:00Z',
  expiresAt: '2026-01-31T10:00:00Z',
  status: 'ACTIVE',
}
const secret = 'peel_pat_token-id.test-secret'

async function open(
  tokens: unknown[] = [],
  projects: unknown[] = [{ name: 'Finance', projectIdApi: { id: 'project' } }],
  path = '/integrations',
) {
  client.GET.mockImplementation(
    async (path) =>
      ({
        response: { ok: true },
        data: path === '/api/me/tokens' ? tokens : projects,
      }) as never,
  )
  const pinia = createPinia()
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', name: 'home', component: { template: '<div />' } },
      { path: '/integrations', name: 'integrations', component: ApiIntegrationsView },
    ],
  })
  await router.push(path)
  const wrapper = mount(ApiIntegrationsView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, auth: useAuthStore(pinia) }
}

beforeEach(() => vi.resetAllMocks())
afterEach(() => vi.unstubAllGlobals())

describe('API integrations', () => {
  it('shows a prominent project creation action and mentions joining when no project is available', async () => {
    const { wrapper } = await open([], [])
    expect(wrapper.get('.project-empty-state').text()).toContain(
      'join an existing project by invitation',
    )
    expect(wrapper.get('.project-empty-state a').text()).toBe('Create project')
    expect(wrapper.get('.project-empty-state a').attributes('href')).toBe('/?create=api-token')
    expect(wrapper.find('.token-form').exists()).toBe(false)
    wrapper.unmount()
  })

  it('selects the returned project even when multiple projects exist', async () => {
    const { wrapper } = await open(
      [],
      [
        { name: 'Finance', projectIdApi: { id: 'project' } },
        { name: 'Labels', projectIdApi: { id: 'labels' } },
      ],
      '/integrations?project=labels',
    )
    expect(wrapper.get('select').element.value).toBe('labels')
    wrapper.unmount()
  })

  it('creates a project-bound token and shows the secret only until dismissed', async () => {
    client.POST.mockResolvedValue({ data: { metadata: token, token: secret } } as never)
    const { wrapper } = await open()
    await wrapper.get('input[maxlength="100"]').setValue(' CI Agent ')
    const scriptOptions = wrapper.get('.token-scope-groups fieldset').findAll('input')
    await scriptOptions[0]!.setValue(false)
    await scriptOptions[1]!.setValue(true)
    expect(scriptOptions[0]!.element.checked).toBe(true)
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(client.POST).toHaveBeenCalledWith('/api/me/tokens', {
      body: {
        name: 'CI Agent',
        projectId: 'project',
        expiresInDays: 30,
        scopes: ['SCRIPTS_WRITE', 'SCRIPTS_READ'],
      },
    })
    expect((wrapper.get('.token-secret input').element as HTMLInputElement).value).toBe(secret)
    await wrapper.findAll('.token-secret button')[1]!.trigger('click')
    expect(wrapper.find('.token-secret').exists()).toBe(false)
    expect(wrapper.get('.token-list').text()).toContain('CI Agent')
    wrapper.unmount()
  })

  it('clears the displayed secret when the session expires', async () => {
    client.POST.mockResolvedValue({ data: { metadata: token, token: secret } } as never)
    const { wrapper, auth } = await open()
    await wrapper.get('input[maxlength="100"]').setValue('CI Agent')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(wrapper.find('.token-secret').exists()).toBe(true)
    auth.sessionExpired = true
    await flushPromises()
    expect(wrapper.find('.token-secret').exists()).toBe(false)
    wrapper.unmount()
  })

  it('changes the status only after confirmed revocation', async () => {
    const confirm = vi.fn().mockReturnValueOnce(false).mockReturnValueOnce(true)
    vi.stubGlobal('confirm', confirm)
    client.DELETE.mockResolvedValue({ response: { ok: true } } as never)
    const { wrapper } = await open([token])
    await wrapper.get('.token-list button').trigger('click')
    expect(client.DELETE).not.toHaveBeenCalled()
    await wrapper.get('.token-list button').trigger('click')
    await flushPromises()
    expect(confirm).toHaveBeenCalledTimes(2)
    expect(client.DELETE).toHaveBeenCalledWith('/api/me/tokens/{tokenId}', {
      params: { path: { tokenId: token.id } },
    })
    expect(wrapper.get('.token-list').text()).toContain('Revoked')
    expect(wrapper.find('.token-list button').exists()).toBe(false)
    wrapper.unmount()
  })
})
