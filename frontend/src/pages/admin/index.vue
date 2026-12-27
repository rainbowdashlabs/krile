<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
/**
 * The start of the area below `/admin`.
 */
definePageMeta({layout: 'admin'})
const {t} = useI18n()
</script>

<template>
  <ViewContent :title="t('admin.title')" :subtitle="t('admin.subtitle')">
    <p>{{ t('admin.empty') }}</p>
  </ViewContent>
</template>
