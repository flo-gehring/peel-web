import { api } from '@/adapter/client'
import { useAuthStore } from '@/stores/auth'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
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
  projectArchived: false,
}
const secret = 'peel_pat_token-id.test-secret'

async function open(tokens: unknown[] = []) {
  client.GET.mockImplementation(
    async (path) =>
      ({
        response: { ok: true },
        data:
          path === '/api/me/tokens'
            ? tokens
            : [{ name: 'Finance', projectIdApi: { id: 'project' } }],
      }) as never,
  )
  const pinia = createPinia()
  const placeholder = { template: '<div />' }
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/integrations', component: placeholder },
      { path: '/projects/:projectId', name: 'project', component: placeholder },
    ],
  })
  await router.push('/integrations')
  const wrapper = mount(ApiIntegrationsView, {
    attachTo: document.body,
    global: { plugins: [pinia, router] },
  })
  await flushPromises()
  return { wrapper, auth: useAuthStore(pinia) }
}

beforeEach(() => vi.resetAllMocks())
afterEach(() => vi.unstubAllGlobals())

describe('API integrations', () => {
  it('opens a modal after creating a project-bound token and clears the secret when dismissed', async () => {
    client.POST.mockResolvedValue({ data: { metadata: token, token: secret } } as never)
    const { wrapper } = await open()
    await wrapper.get('input[maxlength="100"]').setValue(' CI Agent ')
    expect(
      wrapper
        .findAll('.token-scope input')
        .map((option) => (option.element as HTMLInputElement).checked),
    ).toEqual([true, true, true, true, true, true, true, true, false, false])
    const scriptOptions = wrapper.get('.token-scope-groups fieldset').findAll('input')
    await scriptOptions[0]!.setValue(false)
    expect(scriptOptions[1]!.element.checked).toBe(false)
    await scriptOptions[1]!.setValue(true)
    expect(scriptOptions[0]!.element.checked).toBe(true)
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(client.POST).toHaveBeenCalledWith('/api/me/tokens', {
      body: {
        name: 'CI Agent',
        projectId: 'project',
        expiresInDays: 30,
        scopes: expect.arrayContaining([
          'SCRIPTS_READ',
          'SCRIPTS_WRITE',
          'SCRIPTS_RUN',
          'DOCUMENTS_READ',
          'DOCUMENTS_WRITE',
          'DOCUMENTS_PREVIEW',
          'RENDER_CONFIGS_READ',
          'RENDER_CONFIGS_WRITE',
        ]),
      },
    })
    expect(wrapper.get('dialog').element.open).toBe(true)
    expect((wrapper.get('dialog input').element as HTMLInputElement).value).toBe(secret)
    await wrapper.findAll('.token-secret button')[1]!.trigger('click')
    expect(wrapper.find('.token-secret').exists()).toBe(false)
    expect(wrapper.get('.token-list').text()).toContain('CI Agent')
    wrapper.unmount()
  })

  it('shows copy errors inside the modal and clears the token when Escape cancels it', async () => {
    const writeText = vi.fn().mockRejectedValue(new Error('Clipboard unavailable'))
    vi.stubGlobal('navigator', { clipboard: { writeText } })
    client.POST.mockResolvedValue({ data: { metadata: token, token: secret } } as never)
    const { wrapper } = await open()
    await wrapper.get('input[maxlength="100"]').setValue('CI Agent')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    await wrapper.get('dialog button').trigger('click')
    await flushPromises()
    expect(writeText).toHaveBeenCalledWith(secret)
    expect(wrapper.get('dialog [role="alert"]').text()).toContain('copy it manually')
    await wrapper.get('dialog').trigger('cancel')
    expect(wrapper.find('dialog').exists()).toBe(false)
    expect(wrapper.html()).not.toContain(secret)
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
    const revoked = wrapper.get('details')
    expect(revoked.element.open).toBe(false)
    expect(revoked.get('summary').text()).toBe('Revoked and blocked tokens (1)')
    expect(revoked.get('.status-revoked').text()).toBe('Revoked')
    expect(wrapper.find('.token-list button').exists()).toBe(false)
    wrapper.unmount()
  })

  it('links accessible projects and separates revoked tokens from active and expired tokens', async () => {
    const { wrapper } = await open([
      {
        ...token,
        id: 'expired',
        name: 'Old automation',
        status: 'EXPIRED',
        projectId: 'old-project',
      },
      { ...token, id: 'revoked', name: 'Revoked automation', status: 'REVOKED' },
      token,
    ])
    const lists = wrapper.findAll('.token-list')
    const current = lists[0]!
    expect(current.get('.status-active').text()).toBe('Active')
    expect(current.get('.status-expired').text()).toBe('Expired')
    expect(current.find('.status-revoked').exists()).toBe(false)
    expect(current.get('a').text()).toBe('Finance')
    expect(current.get('a').attributes('href')).toBe('/projects/project')
    expect(current.findAll('a')).toHaveLength(1)
    expect(current.get('time').attributes('datetime')).toBe(token.expiresAt)
    expect(current.findAll('dt').map((term) => term.text())).toEqual([
      'Status',
      'Project',
      'Expires',
      'Permissions',
      'Status',
      'Project',
      'Expires',
      'Permissions',
    ])
    const revoked = wrapper.get('details')
    expect(revoked.element.open).toBe(false)
    expect(revoked.get('.status-revoked').text()).toBe('Revoked')
    wrapper.unmount()
  })

  it('labels archive restrictions and hides blocked project links even when the project list is stale', async () => {
    const { wrapper } = await open([
      { ...token, name: 'Archived project token', projectArchived: true },
      { ...token, id: 'deleted', name: 'Deleted project token', status: 'PROJECT_DELETED' },
      { ...token, id: 'deleting', name: 'Deleting project token', status: 'PROJECT_DELETING' },
      { ...token, id: 'lost', name: 'Lost access token', status: 'PROJECT_ACCESS_REVOKED' },
    ])
    const archived = wrapper.get('.token-list .token-card')
    expect(archived.get('a').attributes('href')).toBe('/projects/project')
    expect(archived.get('.project-archived').text()).toBe('Archived · Read-only')
    expect(archived.get('.status-active').text()).toBe('Active')

    const blocked = wrapper.get('details')
    expect(blocked.element.open).toBe(false)
    expect(blocked.findAll('a')).toHaveLength(0)
    expect(blocked.get('.status-project-deleted').text()).toBe('Project deleted')
    expect(blocked.get('.status-project-deleting').text()).toBe('Project deletion in progress')
    expect(blocked.get('.status-project-access-revoked').text()).toBe('Project access lost')
    expect(blocked.findAll('button')).toHaveLength(1)
    wrapper.unmount()
  })
})
