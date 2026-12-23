import { mount } from '@vue/test-utils'
import { afterEach, expect, it } from 'vitest'
import { nextTick } from 'vue'
import { setLocale } from '@/i18n'
import HelpLink from './HelpLink.vue'
import topics from '@/helpTopics.json'

afterEach(() => {
  setLocale('en')
  localStorage.removeItem('peel.locale')
})

it('opens each static help topic in a new tab without passing the current URL', () => {
  setLocale('de')
  for (const topic of Object.keys(topics) as (keyof typeof topics)[]) {
    const link = mount(HelpLink, { props: { topic } })
    expect(link.attributes('href')).toBe('/hilfe/' + topics[topic])
    expect(link.attributes('target')).toBe('_blank')
    expect(link.attributes('rel')).toContain('noreferrer')
    expect(link.attributes('aria-label')).toContain('neuem Tab')
    link.unmount()
  }
})

it('announces the German fallback when the interface switches to English', async () => {
  setLocale('de')
  const link = mount(HelpLink, { props: { topic: 'web.jobs.csv' } })
  expect(link.attributes('aria-label')).toContain('CSV vorbereiten')
  setLocale('en')
  await nextTick()
  expect(link.attributes('aria-label')).toContain('German help')
  expect(link.attributes('href')).toBe('/hilfe/web/druck.html#csv')
})
