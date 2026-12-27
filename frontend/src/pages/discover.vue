<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
/**
 * The directory of public repositories.
 */
const {t} = useI18n()
</script>

<template>
  <ViewContent :title="t('discover.title')" :subtitle="t('discover.subtitle')">
    <p>{{ t('discover.empty') }}</p>
  </ViewContent>
</template>
