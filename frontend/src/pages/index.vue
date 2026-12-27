<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
/**
 * The start page. A login that did not finish returns here with `?login=failed`.
 */
const {t} = useI18n()
const route = useRoute()
const loginFailed = computed(() => route.query.login === 'failed')
</script>

<template>
  <ViewContent :title="t('home.title')" :subtitle="t('home.subtitle')">
    <div class="space-y-4">
      <ErrorContainer v-if="loginFailed" data-testid="login-failed">{{ t('home.loginFailed') }}</ErrorContainer>
      <p>{{ t('home.intro') }}</p>
      <LinkButton :icon="['fas', 'compass']" to="/discover">{{ t('nav.discover') }}</LinkButton>
    </div>
  </ViewContent>
</template>
