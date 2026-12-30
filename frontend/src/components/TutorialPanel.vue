<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Eye, Settings } from '@lucide/vue'
import { t } from '@/i18n'
import { useTutorialStore, exampleRate, correctResult, referencesScript } from '@/stores/tutorial'
import { useProjectFileStore } from '@/stores/projectFiles'
import { useEditorDraftStore } from '@/stores/editorDrafts'
import { useDocumentDraftStore } from '@/stores/documentDrafts'
import { useDocumentPreviewStore } from '@/stores/documentPreview'
import { useRunBindingsStore } from '@/stores/runBindings'
import { useRunOutputStore } from '@/stores/runOutput'
import { useAuthStore } from '@/stores/auth'

const props = defineProps<{ projectId: string }>()
const auth = useAuthStore()
const tutorial = useTutorialStore()
const progress = computed(() =>
  tutorial.progress?.project === props.projectId ? tutorial.progress : undefined,
)
watch(
  () => auth.userId,
  (userId) => {
    if (userId && !tutorial.state) void tutorial.load().catch(() => undefined)
  },
  { immediate: true },
)
const files = useProjectFileStore()
const drafts = useEditorDraftStore()
const documents = useDocumentDraftStore()
const output = useRunOutputStore()
const bindings = useRunBindingsStore()
const previews = useDocumentPreviewStore()
const wrong = ref(false)
const loading = ref(false)
const failed = ref(false)
const completing = ref(false)
const completionFailed = ref(false)
const completedHere = ref(false)
const kinds = ['script', 'document'] as const
const candidates = computed(() => {
  const local = Object.values(files.loaded).filter((file) => file.projectId?.id === props.projectId)
  return {
    script: local.filter((file) => file.content?.type === 'script'),
    document: local.filter((file) => file.content?.type === 'document'),
  }
})

async function restore() {
  const p = progress.value
  if (!p) return
  loading.value = true
  failed.value = false
  try {
    const list = await files.list(props.projectId)
    if (p !== progress.value) return
    await Promise.all(
      kinds.map(async (kind) => {
        const id = p[kind]
        if (!id) return
        if (list.some((file) => file.id === id)) await files.load(props.projectId, id)
        else {
          delete p[kind]
          if (kind === 'script') p.runs = []
          p.previews = []
          p.answered = false
        }
      }),
    )
  } catch {
    failed.value = true
  } finally {
    loading.value = false
  }
}
watch(
  progress,
  (p) => {
    if (p?.script || p?.document) void restore()
  },
  { immediate: true },
)

watch(
  [candidates, loading, failed],
  () => {
    const p = progress.value
    if (!p || loading.value || failed.value) return
    for (const kind of kinds) {
      const choices = candidates.value[kind]
      if (!choices.some((file) => file.id === p[kind])) {
        p[kind] = choices.length === 1 ? choices[0]?.id : undefined
        if (choices.length === 1) {
          if (kind === 'script') p.scriptVersion = undefined
          else p.documentVersion = undefined
        }
      }
    }
  },
  { immediate: true },
)
const script = computed(() => files.loaded[progress.value?.script ?? ''])
const doc = computed(() => files.loaded[progress.value?.document ?? ''])
const ready = computed(() => !!progress.value && !loading.value && !failed.value)
const scriptSaved = computed(() => {
  const file = script.value
  const content = file?.content
  return (
    !!file?.id &&
    content?.type === 'script' &&
    !!content.source?.trim() &&
    !drafts.draftsById[file.id]?.dirty
  )
})
const scriptReady = computed(() => {
  const file = script.value
  const content = file?.content
  return (
    scriptSaved.value &&
    !!file?.id &&
    content?.type === 'script' &&
    ['kapital', 'zinssatz'].every((name) =>
      content.expectedBindings?.some((b) => b.name === name),
    ) &&
    !files.metadataDirty(file.id)
  )
})
const linked = computed(
  () =>
    !!doc.value?.id &&
    !!script.value?.id &&
    doc.value.content?.type === 'document' &&
    referencesScript(doc.value.content.document, script.value.id) &&
    !documents.getDraft(doc.value.id)?.dirty &&
    !files.metadataDirty(doc.value.id),
)

watch(
  [ready, script, doc],
  () => {
    const p = progress.value
    if (!p || !ready.value) return
    if (p.scriptVersion !== script.value?.version) {
      p.scriptVersion = script.value?.version
      p.runs = []
      p.previews = []
      p.answered = false
    }
    if (p.documentVersion !== doc.value?.version) {
      p.documentVersion = doc.value?.version
      p.previews = []
      p.answered = false
    }
  },
  { immediate: true },
)
function select(kind: (typeof kinds)[number], event: Event) {
  const p = progress.value
  if (!p) return
  p[kind] = (event.target as HTMLSelectElement).value
  if (kind === 'script') p.scriptVersion = undefined
  else p.documentVersion = undefined
}

watch([() => output.response, scriptReady, script, ready], () => {
  const p = progress.value
  const request = output.request
  const content = script.value?.content
  if (
    !p ||
    !ready.value ||
    !scriptReady.value ||
    !request ||
    content?.type !== 'script' ||
    request.panelId !== 'editor-script-' + p.script ||
    request.script !== content.source ||
    JSON.stringify(request.expectedNames) !==
      JSON.stringify(content.expectedBindings?.map((b) => b.name))
  )
    return
  const rate = exampleRate(request.bindings)
  if (rate && correctResult(output.response?.result, rate) && !p.runs.includes(rate))
    p.runs.push(rate)
})

const preview = computed(() => previews.previews[progress.value?.document ?? ''])
const signature = computed(() => {
  const draft = documents.getDraft(progress.value?.document ?? '')
  return JSON.stringify({
    document: draft?.document,
    config: draft?.renderConfigurationId,
    bindings: bindings.rawJson,
  })
})
let pending: { id: number; script: unknown; document: unknown; rate: number } | undefined
watch(
  () => preview.value?.requestId,
  () => {
    const current = preview.value
    pending = undefined
    if (
      !ready.value ||
      !scriptReady.value ||
      !linked.value ||
      !current?.isLoading ||
      current.signature !== signature.value
    )
      return
    const rate = exampleRate(bindings.lastValidBindings)
    if (rate) pending = { id: current.requestId, script: script.value, document: doc.value, rate }
  },
  { flush: 'sync' },
)
watch(
  () => preview.value?.pdfUrl,
  (url) => {
    const p = progress.value
    if (
      !url ||
      !p ||
      !pending ||
      preview.value?.requestId !== pending.id ||
      !scriptReady.value ||
      !linked.value ||
      pending.script !== script.value ||
      pending.document !== doc.value ||
      signature.value !== preview.value.signature
    )
      return
    if (!p.previews.includes(pending.rate)) p.previews.push(pending.rate)
  },
)

const checks = computed(() => [
  true,
  scriptSaved.value,
  scriptReady.value,
  progress.value?.runs.includes(5) ||
    (!bindings.parseError && exampleRate(bindings.lastValidBindings) === 5),
  progress.value?.runs.includes(5),
  linked.value,
  progress.value?.previews.includes(5),
  progress.value?.runs.includes(3),
  progress.value?.previews.includes(3),
  progress.value?.answered,
])
const steps = [
  'tutorialDone',
  'tutorialScript',
  'tutorialInputs',
  'tutorialBindings',
  'tutorialRun',
  'tutorialDocument',
  'tutorialPreview',
  'tutorialCompare',
  'tutorialSecond',
  'tutorialQuiz',
] as const
const activeIndex = computed(() => checks.value.findIndex((done) => !done))
const step = computed(() => steps[activeIndex.value] ?? 'tutorialDone')
const count = computed(() => checks.value.filter(Boolean).length)

async function complete() {
  if (!ready.value || step.value !== 'tutorialDone' || completing.value) return
  completing.value = true
  completionFailed.value = false
  try {
    await tutorial.complete(props.projectId)
    completedHere.value = true
  } catch {
    completionFailed.value = true
  } finally {
    completing.value = false
  }
}

watch(
  [ready, step],
  ([isReady, currentStep]) => {
    if (isReady && currentStep === 'tutorialDone') {
      void complete()
    } else {
      completionFailed.value = false
    }
  },
  { immediate: true },
)
</script>

<template>
  <aside v-if="progress" class="guide" :aria-label="t('tutorialTitle')">
    <button v-if="progress.paused" @click="tutorial.resume">{{ t('tutorialResume') }}</button>
    <template v-else>
      <header>
        <strong>{{ t('tutorialTitle') }}</strong>
        <progress :value="count" :max="steps.length" />
        <span>{{ count }} / {{ steps.length }}</span>
        <button v-if="step !== 'tutorialDone'" @click="progress.paused = true">
          {{ t('tutorialPause') }}
        </button>
      </header>
      <small v-if="tutorial.temporary">{{ t('tutorialTemporary') }}</small>
      <button v-if="failed" @click="restore">{{ t('tutorialRetry') }}</button>
      <template v-else-if="ready">
        <ul>
          <li
            v-for="(label, index) in t('tutorialChecklist').split(' · ')"
            :key="label"
            :class="{ done: checks[index] }"
            :aria-current="index === activeIndex ? 'step' : undefined"
          >
            <span aria-hidden="true">{{
              checks[index] ? '✓' : index === activeIndex ? '●' : '○'
            }}</span>
            {{ label }}
          </li>
        </ul>
        <template v-for="kind in kinds" :key="kind">
          <select
            v-if="candidates[kind].length > 1"
            :aria-label="kind"
            :value="progress[kind] || ''"
            @change="select(kind, $event)"
          >
            <option disabled value="">{{ kind }}</option>
            <option v-for="file in candidates[kind]" :key="file.id" :value="file.id">
              {{ file.name }}
            </option>
          </select>
        </template>
        <p aria-live="polite">
          <strong v-if="step === 'tutorialCompare'" class="back-to-script">
            {{ t('tutorialBackToScript', { name: script?.name || t('script') }) }}
          </strong>
          <Settings v-if="step === 'tutorialInputs'" :size="16" aria-hidden="true" />
          <Eye
            v-else-if="step === 'tutorialPreview' || step === 'tutorialSecond'"
            :size="16"
            aria-hidden="true"
          />
          {{ t(step) }}
        </p>
        <template v-if="step === 'tutorialQuiz'">
          <button @click="wrong = true">{{ t('tutorialRate') }}</button>
          <button @click="progress.answered = true">{{ t('tutorialFormula') }}</button>
          <button @click="wrong = true">{{ t('tutorialResult') }}</button>
          <span v-if="wrong" role="status">{{ t('tutorialHint') }}</span>
        </template>
        <template v-else-if="step === 'tutorialDone'">
          <span v-if="completing" role="status">{{ t('tutorialCompleting') }}</span>
          <template v-if="completionFailed">
            <span role="alert">{{ t('tutorialCompleteFailed') }}</span>
            <button class="finish" @click="complete">{{ t('tryAgain') }}</button>
          </template>
        </template>
        <template v-else>
          <code v-if="step === 'tutorialScript'">kapital * zinssatz / 100;</code>
          <code v-else-if="step !== 'tutorialDocument' && step !== 'tutorialInputs'"
            >{"kapital": 1000, "zinssatz":
            {{ step === 'tutorialCompare' || step === 'tutorialSecond' ? 3 : 5 }} }</code
          >
          <details>
            <summary>{{ t('tutorialHelp') }}</summary>
            {{ t('tutorialInstructions') }}
          </details>
        </template>
      </template>
    </template>
  </aside>
  <aside
    v-else-if="
      completedHere &&
      tutorial.state?.status === 'COMPLETED' &&
      tutorial.state.projectId === props.projectId
    "
    class="guide"
    role="status"
  >
    <strong>{{ t('tutorialCongratulations') }}</strong>
    <p>{{ t('tutorialDone') }}</p>
    <a href="/jahreszins.csv" download>{{ t('tutorialCsv') }}</a>
  </aside>
</template>

<style scoped>
.guide {
  padding: 8px 16px;
  max-height: 32vh;
  overflow: auto;
  background: var(--peel-surface);
  border-bottom: 1px solid var(--peel-border);
  font-size: 14px;
  line-height: 1.5;
}
header {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
header button {
  margin-left: auto;
}
ul {
  display: flex;
  gap: 4px 14px;
  flex-wrap: wrap;
  padding: 0;
  margin: 4px 0;
  list-style: none;
  color: var(--peel-muted);
  font-size: 12px;
}
.done {
  color: #81d9ae;
}
li[aria-current='step'] {
  color: #75baff;
  font-weight: 600;
}
progress {
  accent-color: #efc755;
  width: 100px;
}
p svg {
  vertical-align: text-bottom;
  color: #efc755;
}
p {
  margin: 6px 0;
}
.back-to-script {
  display: block;
  color: #75baff;
}
.finish {
  background: #75baff;
  color: #101927;
  font-weight: 600;
}
button,
select,
code {
  border: 1px solid var(--peel-border);
  border-radius: 5px;
  background: #172134;
  color: inherit;
  padding: 4px 8px;
  margin-right: 6px;
}
button,
summary {
  cursor: pointer;
}
summary,
a,
small {
  color: #efc755;
}
details {
  margin-top: 6px;
}
</style>
