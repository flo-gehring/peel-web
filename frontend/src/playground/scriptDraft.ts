import type { ExpectedBinding } from '@/types/script'

export type ScriptDraft = {
  name: string
  source: string
  expectedBindings: ExpectedBinding[]
  bindingsJson: string
}

export function copyDraft(draft: ScriptDraft): ScriptDraft {
  return { ...draft, expectedBindings: draft.expectedBindings.map((binding) => ({ ...binding })) }
}

export function blankDraft(): ScriptDraft {
  return { name: '', source: '', expectedBindings: [], bindingsJson: '{}' }
}
