<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
/**
 * The start of the area below `/manage`.
 */
definePageMeta({layout: 'manage'})
const {t} = useI18n()
</script>

<template>
  <ViewContent :title="t('manage.title')" :subtitle="t('manage.subtitle')">
    <p>{{ t('manage.empty') }}</p>
  </ViewContent>
</template>
