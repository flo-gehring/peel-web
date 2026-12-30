import type { ExpectedBinding } from '@/stores/projectFiles'
import type { MessageKey } from '@/i18n'

export type ScriptDraft = {
  name: string
  source: string
  expectedBindings: ExpectedBinding[]
  bindingsJson: string
}

export const examples: { id: string; label: MessageKey; draft: Omit<ScriptDraft, 'name'> }[] = [
  {
    id: 'simple',
    label: 'playgroundExampleSimple',
    draft: { source: '2 + 3;', expectedBindings: [], bindingsJson: '{}' },
  },
  {
    id: 'position',
    label: 'playgroundExamplePosition',
    draft: {
      source: 'preis * menge;',
      expectedBindings: [
        { name: 'preis', description: 'Price / Preis' },
        { name: 'menge', description: 'Quantity / Menge' },
      ],
      bindingsJson: '{\n  "preis": 4,\n  "menge": 3\n}',
    },
  },
  {
    id: 'interest',
    label: 'playgroundExampleInterest',
    draft: {
      source: 'kapital * zinssatz / 100;',
      expectedBindings: [
        { name: 'kapital', description: 'Capital / Kapital' },
        { name: 'zinssatz', description: 'Interest rate (%) / Zinssatz (%)' },
      ],
      bindingsJson: '{\n  "kapital": 1000,\n  "zinssatz": 5\n}',
    },
  },
]

export function copyDraft(draft: ScriptDraft): ScriptDraft {
  return { ...draft, expectedBindings: draft.expectedBindings.map((binding) => ({ ...binding })) }
}

export function blankDraft(): ScriptDraft {
  return { name: '', source: '', expectedBindings: [], bindingsJson: '{}' }
}
