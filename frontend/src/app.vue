<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
/**
 * The root of the web interface. Page titles, which the page headings set, carry the product name after them.
 */
const {t} = useI18n()

useHead({
  titleTemplate: title => title && title !== t('app.name') ? `${title} · ${t('app.name')}` : t('app.name'),
})
useSeoMeta({ogSiteName: () => t('app.name')})
</script>

<template>
  <NuxtLayout>
    <NuxtPage/>
  </NuxtLayout>
  <ToastContainer/>
</template>
