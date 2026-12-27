<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
/**
 * The start of the area below `/owner`.
 */
definePageMeta({layout: 'owner'})
const {t} = useI18n()
</script>

<template>
  <ViewContent :title="t('owner.title')" :subtitle="t('owner.subtitle')">
    <p>{{ t('owner.empty') }}</p>
  </ViewContent>
</template>
