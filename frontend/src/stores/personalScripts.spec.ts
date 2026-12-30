import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { api } from '@/adapter/client'
import { usePersonalScriptsStore } from './personalScripts'

vi.mock('@/adapter/client', () => ({
  api: { GET: vi.fn(), POST: vi.fn(), PUT: vi.fn(), DELETE: vi.fn() },
}))
const mock = vi.mocked(api)
const initial = {
  id: '32ed4e26-d9a4-4a05-bca0-20d914769b4d',
  name: 'Private',
  source: '1;',
  expectedBindings: [{ name: 'amount', description: '' }],
  bindingsJson: '{"unfinished":',
  version: 3,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
}

describe('personal scripts', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.resetAllMocks()
  })

  it('reopens the exact saved test values and protects drafts from conflicts', async () => {
    const store = usePersonalScriptsStore()
    mock.GET.mockResolvedValueOnce({ data: initial } as never)
    await store.open(initial.id)
    expect(store.draft?.bindingsJson).toBe(initial.bindingsJson)
    expect(store.dirty).toBe(false)
    store.draft!.source = '2;'
    mock.PUT.mockResolvedValueOnce({
      response: { status: 409 },
      error: { error: { code: 'file_version_conflict' } },
    } as never)
    await expect(store.save()).rejects.toMatchObject({ status: 409, code: 'file_version_conflict' })
    expect(store.version).toBe(3)
    expect(store.draft?.source).toBe('2;')
    expect(store.dirty).toBe(true)
  })

  it('keeps edits made during an in-flight save', async () => {
    const store = usePersonalScriptsStore()
    mock.GET.mockResolvedValueOnce({ data: initial } as never)
    await store.open(initial.id)
    store.draft!.source = '2;'
    let acknowledge!: (value: unknown) => void
    mock.PUT.mockReturnValueOnce(
      new Promise((resolve) => {
        acknowledge = resolve
      }) as never,
    )
    const saving = store.save()
    store.draft!.bindingsJson = '{"amount": 3}'
    acknowledge({ data: { ...initial, version: 4, source: '2;' } })
    await saving
    expect(store.draft?.bindingsJson).toBe('{"amount": 3}')
    expect(store.version).toBe(4)
    expect(store.dirty).toBe(true)
  })

  it('retries the same create after an ambiguous failure without losing later edits', async () => {
    const store = usePersonalScriptsStore()
    store.start({ name: 'New', source: '1;', expectedBindings: [], bindingsJson: '{}' })
    mock.POST.mockRejectedValueOnce(new TypeError('Network failed'))
    await expect(store.save()).rejects.toThrow('Network failed')
    const submitted = (mock.POST.mock.calls[0]![1] as unknown as { body: typeof initial }).body
    store.draft!.source = '3;'
    mock.POST.mockResolvedValueOnce({ data: { ...initial, ...submitted, version: 0 } } as never)
    await store.save()
    expect(mock.POST.mock.calls[1]).toEqual(mock.POST.mock.calls[0])
    expect(store.dirty).toBe(true)
    expect(store.draft?.source).toBe('3;')
  })

  it('does not repopulate private drafts after clearing the authenticated workspace', async () => {
    const store = usePersonalScriptsStore()
    let acknowledge!: (value: unknown) => void
    mock.GET.mockReturnValueOnce(
      new Promise((resolve) => {
        acknowledge = resolve
      }) as never,
    )
    const pending = store.open(initial.id)
    store.clear()
    acknowledge({ data: initial })
    await expect(pending).rejects.toMatchObject({ name: 'AbortError' })
    expect(store.draft).toBeNull()
    expect(store.items).toEqual([])
  })

  it('treats a repeated delete of an already missing script as complete', async () => {
    const store = usePersonalScriptsStore()
    mock.GET.mockResolvedValueOnce({ data: initial } as never)
    await store.open(initial.id)
    mock.DELETE.mockResolvedValueOnce({ response: { status: 404, ok: false }, error: {} } as never)
    await store.remove()
    expect(store.draft).toBeNull()
    expect(store.activeId).toBeNull()
  })
})
