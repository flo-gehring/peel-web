import { reactive } from 'vue'
import { describe, expect, it, vi } from 'vitest'
import { createRunBindingsState } from '@/stores/runBindings'
import { createRunOutputState } from '@/stores/runOutput'
import { scriptBodySerializer } from '@/adapter/scriptJson'
import { useScriptExecution } from './useScriptExecution'

const request = { name: 'Test', panelId: 'test', script: 'amount;' }
describe('shared script execution', () => {
  it('sends and reads exact numbers through transport and ignores late replies after disposal', async () => {
    const bindings = reactive(createRunBindingsState())
    const output = reactive(createRunOutputState())
    const execution = useScriptExecution(bindings, output)
    bindings.setRawJson('{"amount":9007199254740993}')
    await execution.execute(request, async (values) => {
      expect(scriptBodySerializer(values)).toBe('{"amount":9007199254740993}')
      return { data: '{"result":{"value":9007199254740993}}' }
    })
    expect(scriptBodySerializer(output.response?.result)).toBe('{"value":9007199254740993}')
    let resolve!: (value: { data: string }) => void
    const run = execution.execute(
      request,
      (_values, signal) =>
        new Promise((done) => {
          resolve = done
          signal.addEventListener('abort', () => expect(signal.aborted).toBe(true))
        }),
    )
    execution.dispose()
    resolve({ data: '{"result":{"value":2}}' })
    await run
    expect(output.response).toBeNull()
    expect(output.isRunning).toBe(false)
  })

  it('blocks manual repeats during the server rate-limit window', async () => {
    vi.useFakeTimers()
    const execution = useScriptExecution(
      reactive(createRunBindingsState()),
      reactive(createRunOutputState()),
    )
    const transport = vi.fn().mockResolvedValue({
      response: new Response(null, { status: 429, headers: { 'Retry-After': '2' } }),
    })
    try {
      await execution.execute(request, transport)
      await execution.execute(request, transport)
      expect(transport).toHaveBeenCalledTimes(1)
      await vi.advanceTimersByTimeAsync(2000)
      await execution.execute(request, transport)
      expect(transport).toHaveBeenCalledTimes(2)
    } finally {
      execution.dispose()
      vi.useRealTimers()
    }
  })
})
