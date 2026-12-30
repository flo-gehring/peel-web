import { ref, type UnwrapNestedRefs } from 'vue'
import { t } from '@/i18n'
import { apiErrorMessage } from '@/adapter/apiError'
import { parseScriptJson } from '@/adapter/scriptJson'
import { retryAfterSeconds } from '@/adapter/retryAfter'
import type { createRunBindingsState } from '@/stores/runBindings'
import type { createRunOutputState } from '@/stores/runOutput'

type Bindings = Record<string, unknown>
type RequestInfo = { panelId: string; name: string; script: string; expectedNames?: string[] }
type RunResult = { data?: string; error?: unknown; response?: Response }
type Transport = (bindings: Bindings, signal: AbortSignal) => Promise<RunResult>

export function useScriptExecution(
  bindings: UnwrapNestedRefs<ReturnType<typeof createRunBindingsState>>,
  output: UnwrapNestedRefs<ReturnType<typeof createRunOutputState>>,
) {
  const retryBlocked = ref(false)
  let retryTimer: ReturnType<typeof setTimeout> | undefined
  let controller: AbortController | undefined
  let disposed = false

  async function execute(info: RequestInfo, transport: Transport, unavailable?: string) {
    if (disposed || output.isRunning || retryBlocked.value) return
    const parsed = bindings.parseBindings()
    const id = output.startRun({ ...info, bindings: parsed ?? {} })
    if (!parsed || unavailable || !info.script.trim()) {
      output.setRunError(
        bindings.parseError || unavailable || t('noScriptContentAvailableToRun'),
        id,
      )
      return
    }
    controller = new AbortController()
    try {
      const { data, error, response } = await transport(parsed, controller.signal)
      if (disposed) return
      if (response?.status === 429) {
        const seconds = retryAfterSeconds(response, 60)
        retryBlocked.value = true
        retryTimer = setTimeout(() => {
          retryBlocked.value = false
        }, seconds * 1000)
        output.setRunError(t('playgroundRetryAfter', { seconds }), id)
      } else if (error || !data) {
        output.setRunError(apiErrorMessage(error, t('runRequestFailed')), id)
      } else {
        const result = parseScriptJson(data)
        if (!result || typeof result !== 'object' || Array.isArray(result))
          throw new Error(t('runRequestFailed'))
        output.setRunSuccess(result as { trace?: unknown; result?: unknown }, id)
      }
    } catch (error) {
      if (!disposed)
        output.setRunError(error instanceof Error ? error.message : t('unexpectedRunError'), id)
    }
  }

  // Only for a locally owned output, never for a shared project output.
  function dispose() {
    disposed = true
    controller?.abort()
    clearTimeout(retryTimer)
    output.clearRun()
  }
  return { execute, retryBlocked, dispose }
}
