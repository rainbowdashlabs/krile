<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {NavEntry} from '@rainbowdashlabs/rainbow-ui'

/**
 * The frame of the pages below `/manage`.
 */
const {t} = useI18n()
// TODO: switch between guilds once the API lists the guilds of the user.
const entries = computed<NavEntry[]>(() => [
  {kind: 'link', key: 'manage', label: t('nav.manage'), to: '/manage', icon: ['fas', 'server']},
  {kind: 'link', key: 'discover', label: t('nav.discover'), to: '/discover', icon: ['fas', 'compass']},
])
</script>

<template>
  <AreaShell :entries="entries">
    <slot/>
  </AreaShell>
</template>
