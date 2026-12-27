<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {NuxtError} from '#app'

/**
 * The page shown for an address that leads nowhere, or when a page cannot be built. The status alone decides the
 * text, in the reader's language: on the server, the error handler fills an empty message with an English default.
 */
const props = defineProps<{
  error: NuxtError
}>()

const {t} = useI18n()
const missing = computed(() => props.error.statusCode === 404)
const unreachable = computed(() => props.error.statusCode === 502 || props.error.statusCode === 503)
const title = computed(() => missing.value ? t('error.notFound') : t('error.failed'))
const hint = computed(() => {
  if (missing.value) return t('error.notFoundHint')
  if (unreachable.value) return t('error.unavailable')
  return t('error.failedHint')
})

useSeoMeta({robots: 'noindex'})
</script>

<template>
  <NuxtLayout>
    <ViewContent :title="title">
      <div class="space-y-4" data-testid="error-page">
        <p data-testid="error-hint">{{ hint }}</p>
        <PrimaryButton :icon="['fas', 'compass']" @click="clearError({redirect: '/discover'})">{{ t('nav.discover') }}</PrimaryButton>
      </div>
    </ViewContent>
  </NuxtLayout>
</template>
