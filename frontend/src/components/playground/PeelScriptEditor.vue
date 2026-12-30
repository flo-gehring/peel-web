<script setup lang="ts">
import { ref, watch, onBeforeUnmount, computed } from 'vue'
import VueMonacoEditor from '@/adapter/monacoEditor'
import { definePeelEditorTheme, peelEditorOptions } from '@/adapter/editorTheme'
import { registerPeelLanguage, bindPeelModel, type AnalysisTransport } from '@/adapter/peelLanguage'
import { t } from '@/i18n'
import type { ExpectedBinding } from '@/stores/projectFiles'
import type * as Monaco from 'monaco-editor'

const source = defineModel<string>({ required: true })
const props = defineProps<{
  modelPath: string
  expectedBindings: ExpectedBinding[]
  transport: AnalysisTransport
  disabled?: boolean
}>()
const available = ref(true)
const options = computed(() => ({ ...peelEditorOptions, readOnly: !!props.disabled }))
let monaco: typeof Monaco | undefined
let editor: Monaco.editor.IStandaloneCodeEditor | undefined
let session: ReturnType<typeof bindPeelModel> | undefined
let listener: Monaco.IDisposable | undefined

function beforeMount(api: typeof Monaco) {
  monaco = api
  definePeelEditorTheme(api)
  registerPeelLanguage(api)
}
function bind() {
  session?.dispose()
  session = undefined
  const model = editor?.getModel()
  if (!monaco || !model || props.disabled) return
  session = bindPeelModel(
    monaco,
    model,
    () => ({ expectedBindings: props.expectedBindings }),
    (value) => {
      available.value = value
    },
    props.transport,
  )
}
function mount(instance: Monaco.editor.IStandaloneCodeEditor) {
  editor = instance
  listener = instance.onDidChangeModel(bind)
  bind()
}
watch(
  () => props.expectedBindings,
  () => session?.refresh(),
  { deep: true },
)
watch(() => props.disabled, bind)
onBeforeUnmount(() => {
  session?.dispose()
  listener?.dispose()
})
</script>
<template>
  <div class="peel-script-editor">
    <VueMonacoEditor
      v-model:value="source"
      language="peel"
      :path="modelPath"
      :options="options"
      @before-mount="beforeMount"
      @mount="mount"
      class="editor"
    />
    <p v-if="!available" role="status">{{ t('analysisUnavailable') }}</p>
  </div>
</template>
<style scoped>
.peel-script-editor {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.editor {
  flex: 1;
  min-height: 0;
}
p {
  margin: 0;
  padding: 5px 12px;
  color: var(--peel-muted);
  font-size: 12px;
}
</style>
