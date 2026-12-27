<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {FooterLinks} from '~/api/types'

/**
 * The links of the footer, as this instance sets them; a link it does not set is left out.
 */
const {t} = useI18n()
const {data} = await useFetch<FooterLinks>('/api/v1/links')

const links = computed(() => {
  const set = data.value
  if (!set) return []
  return (['docs', 'invite', 'support', 'privacy', 'tos'] as const)
      .filter(key => set[key])
      .map(key => ({key, href: set[key] as string}))
})
</script>

<template>
  <AppLink v-for="link in links" :key="link.key" :href="link.href">{{ t(`footer.${link.key}`) }}</AppLink>
</template>
