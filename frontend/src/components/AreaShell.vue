<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {NavEntry} from '@rainbowdashlabs/rainbow-ui'

/**
 * The frame of an area behind a login: a sidebar with the area's pages, the header controls and the footer.
 */
defineProps<{
  entries: NavEntry[]
}>()

const {t} = useI18n()
const route = useRoute()
</script>

<template>
  <SidebarLayout :title="t('app.name')">
    <template #brand="{collapsed}">
      <NuxtLink to="/" class="font-semibold" :class="collapsed ? 'lg:hidden' : ''">{{ t('app.name') }}</NuxtLink>
    </template>
    <template #sidebar="{close, collapsed}">
      <NavSidebar :entries="entries" :current-path="route.path" :collapsed="collapsed" @navigate="close"/>
    </template>
    <template #header>
      <HeaderActions/>
    </template>
    <slot/>
    <template #footer>
      <FooterLinks/>
    </template>
  </SidebarLayout>
</template>
