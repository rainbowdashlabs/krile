<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {NavEntry} from '@rainbowdashlabs/rainbow-ui'

/**
 * The frame of the pages below `/admin`.
 */
const {t} = useI18n()

const entries = computed<NavEntry[]>(() => [
  {kind: 'link', key: 'admin', label: t('nav.admin'), to: '/admin', icon: ['fas', 'gear']},
  {kind: 'link', key: 'discover', label: t('nav.discover'), to: '/discover', icon: ['fas', 'compass']},
])
</script>

<template>
  <AreaShell :entries="entries">
    <slot/>
  </AreaShell>
</template>
