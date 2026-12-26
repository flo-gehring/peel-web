import { loader, VueMonacoEditor } from '@guolao/vue-monaco-editor'
import { defineAsyncComponent } from 'vue'
import EditorWorker from 'monaco-editor/editor/editor.worker.js?worker'
import JsonWorker from 'monaco-editor/language/json/json.worker.js?worker'

export default defineAsyncComponent(async () => {
  // Keep the editor and workers on the versions audited in package-lock.json.
  self.MonacoEnvironment = {
    getWorker(_moduleId, label) {
      return label === 'json' ? new JsonWorker() : new EditorWorker()
    },
  }
  const monaco = await import('monaco-editor')
  loader.config({ monaco })
  return VueMonacoEditor
})
