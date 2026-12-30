<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'
import SignInForm from '@/components/SignInForm.vue'
import { safeAuthRedirect } from '@/adapter/authRedirect'
import { t } from '@/i18n'
const route = useRoute()
const router = useRouter()
</script>

<template>
  <main class="auth-page">
    <div class="login-entry">
    <SignInForm
      :redirect="route.query.redirect"
      @sent="
        router.replace({
          name: 'one-time-link-sent',
          query: { redirect: safeAuthRedirect(route.query.redirect) },
        })
      "
    />
    <RouterLink class="playground-entry" to="/playground">{{ t('playgroundTryWithoutAccount') }}</RouterLink>
    </div>
  </main>
</template>
<style scoped>
.login-entry { width: min(420px, 100%); display: grid; gap: 16px; }
.playground-entry { text-align: center; color: var(--peel-accent); padding: 12px; border: 1px solid var(--peel-border); border-radius: 8px; }
</style>
