<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { t } from '@/i18n'
import { api } from '@/adapter/client'
import { apiErrorMessage } from '@/adapter/apiError'
import type { AnalysisTransport } from '@/adapter/peelLanguage'
import { createRunBindingsState } from '@/stores/runBindings'
import { createRunOutputState } from '@/stores/runOutput'
import type { ExpectedBinding } from '@/stores/projectFiles'
import PeelScriptEditor from './PeelScriptEditor.vue'
import ExpectedBindingsEditor from '@/components/ExpectedBindingsEditor.vue'
import BindingsEditor from '@/components/BindingsEditor.vue'
import RunOutput from '@/components/RunOutput.vue'

const props = defineProps<{ mode: 'public' | 'personal'; name: string; disabled?: boolean }>()
const source = defineModel<string>('source', { required: true })
const expected = defineModel<ExpectedBinding[]>('expectedBindings', { required: true })
const json = defineModel<string>('bindingsJson', { required: true })
const emit = defineEmits<{ save: [] }>()
const bindings = reactive(createRunBindingsState())
const output = reactive(createRunOutputState())
// Each mounted workspace owns its models and output, even across route changes.
const modelPath = `peel://playground/${props.mode}/${crypto.randomUUID()}`
const expectedNames = computed(() =>
  expected.value.flatMap((binding) => (binding.name ? [binding.name] : [])),
)
const expectedOpen = ref(false)
const retryBlocked = ref(false)
let retryTimer: ReturnType<typeof setTimeout> | undefined
let controller: AbortController | undefined
let disposed = false
watch(
  json,
  (value) => {
    if (bindings.rawJson !== value) bindings.setRawJson(value)
  },
  { immediate: true },
)
watch(
  () => bindings.rawJson,
  (value) => {
    if (value !== json.value) json.value = value
  },
  { flush: 'sync' },
)

const analyze: AnalysisTransport = (_, script, expectedBindings, signal) =>
  api.POST(props.mode === 'public' ? '/api/playground/analyze' : '/api/me/playground/analyze', {
    body: { script, expectedBindings },
    signal,
  })

async function run() {
  if (props.disabled || output.isRunning || retryBlocked.value) return
  const parsed = bindings.parseBindings()
  const script = source.value
  const id = output.startRun({
    panelId: modelPath,
    name: props.name || t('script'),
    script,
    bindings: parsed ?? {},
    expectedNames: expectedNames.value,
  })
  if (!parsed || !script.trim()) {
    output.setRunError(bindings.parseError || t('noScriptContentAvailableToRun'), id)
    return
  }
  controller = new AbortController()
  try {
    const { data, error, response } = await api.PUT(
      props.mode === 'public' ? '/api/playground/run' : '/api/me/playground/run',
      {
        body: {
          script,
          expectedBindings: expected.value.map((binding) => ({ ...binding })),
          bindings: parsed,
        },
        signal: controller.signal,
      },
    )
    if (disposed) return
    if (response?.status === 429) {
      const wait = Number(response.headers.get('Retry-After') ?? 60)
      const seconds = Number.isFinite(wait) ? Math.max(1, wait) : 60
      retryBlocked.value = true
      retryTimer = setTimeout(() => {
        retryBlocked.value = false
      }, seconds * 1000)
      output.setRunError(t('playgroundRetryAfter', { seconds }), id)
    } else if (error || !data) output.setRunError(apiErrorMessage(error, t('runRequestFailed')), id)
    else output.setRunSuccess(data, id)
  } catch (error) {
    if (disposed) return
    output.setRunError(error instanceof Error ? error.message : t('unexpectedRunError'), id)
  }
}
function shortcut(event: KeyboardEvent) {
  if (!(event.ctrlKey || event.metaKey) || event.altKey || event.isComposing) return
  if (event.key === 'Enter' || (props.mode === 'personal' && event.key.toLowerCase() === 's')) {
    event.preventDefault()
    event.stopPropagation()
    if (event.key === 'Enter') void run()
    else if (!props.disabled) emit('save')
  }
}
onBeforeUnmount(() => {
  disposed = true
  controller?.abort()
  clearTimeout(retryTimer)
  output.clearRun()
})
</script>
<template>
  <section class="script-workspace" :inert="disabled" @keydown.capture="shortcut">
    <div class="actions">
      <button
        type="button"
        class="run"
        :disabled="disabled || output.isRunning || retryBlocked"
        @click="run"
      >
        {{ output.isRunning ? t('running') : t('run') }} <span class="shortcut">Ctrl+Enter</span>
      </button>
      <button type="button" :aria-expanded="expectedOpen" @click="expectedOpen = !expectedOpen">
        {{ t('expectedBindings') }}
      </button>
      <slot name="actions" />
    </div>
    <div class="workspace-grid">
      <section class="source pane">
        <h2>{{ t('script') }}</h2>
        <PeelScriptEditor
          v-model="source"
          :model-path="modelPath + '.peel'"
          :expected-bindings="expected"
          :transport="analyze"
          :disabled="disabled"
        />
      </section>
      <aside class="inputs pane">
        <section v-if="expectedOpen" class="expected">
          <h2>{{ t('expectedBindings') }}</h2>
          <ExpectedBindingsEditor :document-id="modelPath" v-model="expected" />
        </section>
        <section class="test-values">
          <h2>{{ t('playgroundTestValues') }}</h2>
          <BindingsEditor
            :bindings-store="bindings"
            :expected-names="expectedNames"
            :model-path="modelPath + '.json'"
          />
        </section>
      </aside>
      <section class="output pane">
        <RunOutput :output="output" />
      </section>
    </div>
  </section>
</template>
<style scoped>
.script-workspace {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
  min-width: 0;
}
.actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 9px 12px;
  background: var(--peel-surface);
  border: 1px solid var(--peel-border);
}
button {
  cursor: pointer;
  border: 1px solid var(--peel-border);
  background: var(--peel-raised);
  color: var(--peel-text);
  padding: 7px 12px;
  border-radius: 6px;
}
button:disabled {
  opacity: 0.5;
  cursor: default;
}
.run {
  background: var(--peel-accent);
  color: #141414;
  font-weight: 600;
}
.shortcut {
  font-size: 11px;
  opacity: 0.7;
  margin-left: 6px;
}
.workspace-grid {
  display: grid;
  flex: 1;
  min-height: 550px;
  grid-template-columns: minmax(0, 3fr) minmax(250px, 2fr);
  grid-template-rows: minmax(300px, 3fr) minmax(180px, 2fr);
  gap: 1px;
  background: var(--peel-border);
  border: 1px solid var(--peel-border);
}
.pane {
  background: var(--peel-background);
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
}
h2 {
  font-size: 13px;
  font-weight: 600;
  margin: 0;
  padding: 9px 12px;
  background: var(--peel-surface);
  border-bottom: 1px solid var(--peel-border);
}
.source > :deep(.peel-script-editor) {
  flex: 1;
  min-height: 0;
}
.inputs,
.test-values {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
}
.expected {
  overflow: auto;
  max-height: 50%;
  padding: 0 12px 12px;
  border-bottom: 1px solid var(--peel-border);
}
.expected h2 {
  margin: 0 -12px 8px;
}
.test-values > :deep(.bindings-container) {
  flex: 1;
  min-height: 0;
}
.output {
  grid-column: 1 / -1;
}
@media (max-width: 760px) {
  .workspace-grid {
    grid-template-columns: minmax(0, 1fr);
    grid-template-rows: 340px 310px 240px;
  }
  .output {
    grid-column: auto;
  }
}
</style>
