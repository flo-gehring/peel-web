import { describe, expect, it, vi } from 'vitest'
import { visibleSymbols, registerPeelLanguage, bindPeelModel } from './peelLanguage'
import type * as Monaco from 'monaco-editor'
import type { components } from '@/types/api'

vi.mock('@/adapter/client', () => ({ api: { POST: vi.fn() } }))
type Analysis = components['schemas']['AnalysisResult']

describe('PEEL completion scopes', () => {
  it('uses the nearest declaration and excludes future and unrelated names', () => {
    const analysis: Analysis = {
      scopes: [
        { id: 0, parentId: -1, start: 0, end: 40, openEnded: true },
        { id: 1, parentId: 0, start: 5, end: 25, openEnded: false },
        { id: 2, parentId: 1, start: 10, end: 20, openEnded: false },
      ],
      symbols: [
        { id: 0, name: 'input', kind: 'VARIABLE', origin: 'EXTERNAL', scopeId: 0, visibleFrom: 0 },
        { id: 1, name: 'x', kind: 'VARIABLE', origin: 'LOCAL', scopeId: 1, visibleFrom: 8 },
        { id: 2, name: 'x', kind: 'PARAMETER', origin: 'LOCAL', scopeId: 2, visibleFrom: 10 },
        { id: 3, name: 'later', kind: 'VARIABLE', origin: 'LOCAL', scopeId: 1, visibleFrom: 22 },
      ],
    }
    expect(visibleSymbols(analysis, 15).map((symbol) => symbol.id)).toEqual([2, 0])
    expect(visibleSymbols(analysis, 21).map((symbol) => symbol.id)).toEqual([1, 0])
    expect(visibleSymbols(analysis, 25).map((symbol) => symbol.id)).toEqual([0])
    expect(visibleSymbols(analysis, 40).map((symbol) => symbol.id)).toEqual([0])
  })
})

describe('PEEL language registration', () => {
  it('registers providers once per Monaco instance', () => {
    const monaco = {
      languages: Object.fromEntries(
        [
          'register',
          'setMonarchTokensProvider',
          'setLanguageConfiguration',
          'registerCompletionItemProvider',
          'registerHoverProvider',
          'registerDocumentSemanticTokensProvider',
        ].map((name) => [name, vi.fn()]),
      ),
    }
    registerPeelLanguage(monaco as unknown as typeof Monaco)
    registerPeelLanguage(monaco as unknown as typeof Monaco)
    expect(monaco.languages.register).toHaveBeenCalledTimes(1)
    expect(monaco.languages.registerCompletionItemProvider).toHaveBeenCalledTimes(1)
  })
})

describe('analysis retry lifecycle', () => {
  function modelHarness() {
    let change = () => {}
    let source = 'first;'
    const model = {
      uri: { toString: () => 'peel://retry-test' },
      getValue: () => source,
      isDisposed: () => false,
      onDidChangeContent: (callback: () => void) => {
        change = callback
        return { dispose: vi.fn() }
      },
    } as unknown as Monaco.editor.ITextModel
    const monaco = { editor: { setModelMarkers: vi.fn() } } as unknown as typeof Monaco
    return {
      monaco,
      model,
      edit: (text: string) => {
        source = text
        change()
      },
    }
  }

  it('retries 503 without another keystroke, then stops at three retries', async () => {
    vi.useFakeTimers()
    const { monaco, model } = modelHarness()
    const availability = vi.fn()
    const transport = vi.fn().mockResolvedValue({ response: new Response(null, { status: 503 }) })
    const binding = bindPeelModel(
      monaco,
      model,
      () => ({ expectedBindings: [] }),
      availability,
      transport,
    )
    try {
      await vi.advanceTimersByTimeAsync(5000)
      expect(transport).toHaveBeenCalledTimes(4)
      expect(availability).toHaveBeenLastCalledWith(false)
    } finally {
      binding.dispose()
      vi.useRealTimers()
    }
  })

  it('does not let a stale 429 postpone the latest source or retry after disposal', async () => {
    vi.useFakeTimers()
    const { monaco, model, edit } = modelHarness()
    let settle!: (result: unknown) => void
    const transport = vi
      .fn()
      .mockReturnValueOnce(
        new Promise((resolve) => {
          settle = resolve
        }),
      )
      .mockResolvedValue({ data: { symbols: [], diagnostics: [] } })
    const availability = vi.fn()
    const binding = bindPeelModel(
      monaco,
      model,
      () => ({ expectedBindings: [] }),
      availability,
      transport,
    )
    try {
      await vi.advanceTimersByTimeAsync(300)
      edit('second;')
      settle({ response: new Response(null, { status: 429, headers: { 'Retry-After': '60' } }) })
      await vi.advanceTimersByTimeAsync(300)
      expect(transport).toHaveBeenCalledTimes(2)
      expect(transport.mock.calls[1]?.[1]).toBe('second;')
      expect(availability).toHaveBeenLastCalledWith(true)
      binding.dispose()
      await vi.advanceTimersByTimeAsync(60000)
      expect(transport).toHaveBeenCalledTimes(2)
    } finally {
      binding.dispose()
      vi.useRealTimers()
    }
  })
})
