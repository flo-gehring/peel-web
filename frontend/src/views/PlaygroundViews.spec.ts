import { mount, flushPromises } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { createMemoryHistory, createRouter, RouterView } from 'vue-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '@/adapter/client'
import { useAuthStore } from '@/stores/auth'
import { usePersonalScriptsStore } from '@/stores/personalScripts'
import PersonalPlaygroundView from './PersonalPlaygroundView.vue'
import PublicPlaygroundView from './PublicPlaygroundView.vue'
import { t } from '@/i18n'

vi.mock('@/adapter/client', () => ({
  api: { GET: vi.fn(), POST: vi.fn(), PUT: vi.fn(), DELETE: vi.fn() },
}))
vi.mock('@/components/playground/ScriptWorkspace.vue', () => ({
  default: {
    props: ['source', 'mode', 'bindingsJson'],
    template:
      '<div><input data-testid="source" :value="source" @input="$emit(\'update:source\', $event.target.value)"><slot name="actions"/></div>',
  },
}))

const mock = vi.mocked(api)
async function open(path: string, authenticated: boolean) {
  const pinia = createPinia()
  useAuthStore(pinia).isAuthenticated = authenticated
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/playground', name: 'public-playground', component: PublicPlaygroundView },
      {
        path: '/me/playground/:scriptId?',
        name: 'personal-playground',
        component: PersonalPlaygroundView,
      },
      { path: '/other', component: { template: '<div>Other</div>' } },
    ],
  })
  await router.push(path)
  const wrapper = mount(RouterView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, router, scripts: usePersonalScriptsStore(pinia) }
}

describe('playground navigation', () => {
  beforeEach(() => vi.resetAllMocks())
  it('starts anonymously, changes examples and never requests personal storage', async () => {
    const { wrapper } = await open('/playground', false)
    expect(wrapper.get('[data-testid="source"]').attributes('value')).toBe('2 + 3;')
    await wrapper.get('#public-example').setValue('position')
    expect(wrapper.get('[data-testid="source"]').attributes('value')).toBe('preis * menge;')
    expect(mock.GET).not.toHaveBeenCalled()
    expect(mock.POST).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('saves explicitly with Ctrl+S and warns before leaving a modified script', async () => {
    mock.GET.mockResolvedValue({ data: [] } as never)
    const { wrapper, router, scripts } = await open('/me/playground', true)
    await wrapper.get('.script-list button').trigger('click')
    await flushPromises()
    await wrapper.get('#script-name').setValue('My script')
    await wrapper.get('[data-testid="source"]').setValue('2 + 3;')
    expect(mock.POST).not.toHaveBeenCalled()
    mock.POST.mockImplementationOnce(async (_path, options) => {
      const body = (options as unknown as { body: object }).body
      return {
        data: { ...body, version: 0, createdAt: '2026-01-01', updatedAt: '2026-01-01' },
      } as never
    })
    await wrapper.get('#script-name').trigger('keydown', { key: 's', ctrlKey: true })
    await flushPromises()
    expect(mock.POST).toHaveBeenCalledTimes(1)
    expect(scripts.dirty).toBe(false)
    expect(router.currentRoute.value.params.scriptId).toBe(scripts.activeId)
    await wrapper.get('[data-testid="source"]').setValue('4;')
    const leaving = router.push('/other')
    await flushPromises()
    expect(wrapper.get('[role="dialog"]').text()).toContain(t('unsavedChanges'))
    const cancel = wrapper
      .get('[role="dialog"]')
      .findAll('button')
      .find((button) => button.text() === t('cancel'))!
    await cancel.trigger('click')
    await leaving
    expect(router.currentRoute.value.name).toBe('personal-playground')
    expect(scripts.draft?.source).toBe('4;')
    wrapper.unmount()
  })
})
