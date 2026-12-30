import { t } from '@/i18n'
import { ref } from 'vue'
import { defineStore } from 'pinia'
import { parseScriptJson, stringifyScriptJson } from '@/adapter/scriptJson'
import { isLosslessNumber } from 'lossless-json'

type BindingsMap = Record<string, unknown>

export function createRunBindingsState() {
  const rawJson = ref('{}')
  const parseError = ref<string | null>(null)
  const lastValidBindings = ref<BindingsMap>({})

  function parseBindings(): BindingsMap | null {
    try {
      const parsed = parseScriptJson(rawJson.value)

      if (
        !parsed ||
        typeof parsed !== 'object' ||
        Array.isArray(parsed) ||
        isLosslessNumber(parsed)
      ) {
        parseError.value = t('bindingsJsonMustBeAnObjectAtTheTop')
        return null
      }

      const normalized = parsed as Record<string, unknown>
      const bindings = normalized as BindingsMap
      lastValidBindings.value = bindings
      parseError.value = null
      return bindings
    } catch (error) {
      parseError.value = error instanceof Error ? error.message : t('invalidJson2')
      return null
    }
  }

  function setRawJson(value: string): void {
    rawJson.value = value
    parseBindings()
  }

  function fillExpectedBindings(names: string[]): void {
    const bindings = parseBindings()
    if (!bindings) return
    const missing = names.filter((name) => name.trim() && !Object.hasOwn(bindings, name))
    if (!missing.length) return
    setRawJson(
      stringifyScriptJson(
        { ...bindings, ...Object.fromEntries(missing.map((name) => [name, 0])) },
        2,
      ),
    )
  }

  return {
    rawJson,
    parseError,
    lastValidBindings,
    setRawJson,
    parseBindings,
    fillExpectedBindings,
  }
}

export const useRunBindingsStore = defineStore('runBindings', createRunBindingsState)
