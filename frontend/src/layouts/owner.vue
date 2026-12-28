<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {NavEntry} from '@rainbowdashlabs/rainbow-ui'

/**
 * The frame of the pages below `/owner`.
 */
const {t} = useI18n()

const entries = computed<NavEntry[]>(() => [
  {kind: 'link', key: 'owner', label: t('nav.owner'), to: '/owner', icon: ['fas', 'code-branch']},
  {kind: 'link', key: 'proposals', label: t('nav.proposals'), to: '/owner/proposals', icon: ['fas', 'inbox']},
  {kind: 'link', key: 'discover', label: t('nav.discover'), to: '/discover', icon: ['fas', 'compass']},
])
</script>

<template>
  <AreaShell :entries="entries">
    <slot/>
  </AreaShell>
</template>
