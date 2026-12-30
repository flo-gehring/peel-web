import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useRunBindingsStore } from './runBindings'
import { stringifyScriptJson } from '@/adapter/scriptJson'

describe('run bindings', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
  })

  it('accepts an object containing arbitrary JSON values', () => {
    const store = useRunBindingsStore()

    store.setRawJson('{"number":1,"list":[true],"nested":{"value":null}}')

    expect(store.parseBindings()).toEqual({ number: 1, list: [true], nested: { value: null } })
    expect(store.parseError).toBeNull()
  })

  it.each(['invalid json', '[]', 'null', '42', '"text"'])('rejects %s as bindings', (rawJson) => {
    const store = useRunBindingsStore()

    store.setRawJson(rawJson)

    expect(store.parseBindings()).toBeNull()
    expect(store.parseError).toBeTruthy()
  })

  it('keeps the last valid bindings after invalid input', () => {
    const store = useRunBindingsStore()

    store.setRawJson('{"valid":true}')
    store.setRawJson('not json')

    expect(store.lastValidBindings).toEqual({ valid: true })
  })

  it('adds missing expected inputs without overwriting any existing values', () => {
    const store = useRunBindingsStore()
    store.setRawJson('{"a":1,"c":2,"nullable":null,"disabled":false,"text":"","nested":{"x":3}}')
    store.fillExpectedBindings(['a', 'b', 'nullable', 'disabled', 'text', 'nested', 'b', ''])
    expect(store.parseBindings()).toEqual({
      a: 1,
      c: 2,
      nullable: null,
      disabled: false,
      text: '',
      nested: { x: 3 },
      b: 0,
    })
    const filled = store.rawJson
    store.fillExpectedBindings(['a', 'b'])
    expect(store.rawJson).toBe(filled)
  })

  it('preserves invalid JSON instead of replacing it with the last valid bindings', () => {
    const store = useRunBindingsStore()
    store.setRawJson('{"a":1}')
    store.setRawJson('{"a":')
    store.fillExpectedBindings(['b'])
    expect(store.rawJson).toBe('{"a":')
    expect(store.parseError).toBeTruthy()
  })

  it('handles property names inherited from Object.prototype as missing inputs', () => {
    const store = useRunBindingsStore()
    store.fillExpectedBindings(['constructor', '__proto__'])
    expect(store.parseBindings()).toEqual(JSON.parse('{"constructor":0,"__proto__":0}'))
  })

  it('preserves large integers, decimal precision and exponents through fill and serialization', () => {
    const store = useRunBindingsStore()
    store.setRawJson('{"integer":9007199254740993,"decimal":0.1234567890123456789,"large":1e309}')
    store.fillExpectedBindings(['extra'])
    const serialized = stringifyScriptJson(store.parseBindings())
    expect(serialized).toBe(
      '{"integer":9007199254740993,"decimal":0.1234567890123456789,"large":1e309,"extra":0}',
    )
    store.setRawJson('9007199254740993')
    expect(store.parseBindings()).toBeNull()
  })
})
