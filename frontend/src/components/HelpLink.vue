<script setup lang="ts">
import { CircleHelp } from '@lucide/vue'
import { t } from '@/i18n'
import topics from '@/helpTopics.json'

defineProps<{ topic: keyof typeof topics; showLabel?: boolean }>()
</script>

<template>
  <a
    class="help-link"
    :class="{ 'help-link--labelled': showLabel }"
    :href="'/hilfe/' + topics[topic]"
    target="_blank"
    rel="noopener noreferrer"
    :title="t('helpTopic', { name: t(topic) })"
    :aria-label="t('helpTopic', { name: t(topic) })"
    @click.stop
  >
    <CircleHelp :size="17" aria-hidden="true" />
    <span v-if="showLabel">{{ t(topic) }}</span>
  </a>
</template>

<style scoped>
.help-link {
  display: inline-flex;
  flex: none;
  padding: 4px;
  color: var(--peel-text, #ddd);
  vertical-align: middle;
  border-radius: 5px;
}
.help-link:hover,
.help-link:focus-visible {
  color: var(--peel-accent, #ffdb66);
  background: #ffffff12;
}
.help-link--labelled {
  align-items: center;
  gap: 7px;
  padding: 7px 10px;
  border: 1px solid color-mix(in srgb, currentColor 45%, transparent);
  color: var(--peel-accent, #ffdb66);
  background: color-mix(in srgb, currentColor 8%, transparent);
  border-radius: 6px;
  font-size: 13px;
  font-weight: 600;
  line-height: 1;
  text-decoration: none;
  white-space: nowrap;
}
.help-link--labelled:hover,
.help-link--labelled:focus-visible {
  background: color-mix(in srgb, currentColor 16%, transparent);
}
.help-link--labelled:focus-visible {
  outline: 2px solid currentColor;
  outline-offset: 2px;
}
</style>
