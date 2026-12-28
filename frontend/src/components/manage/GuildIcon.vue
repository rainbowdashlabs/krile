<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {GuildEntry} from '~/api/types'

/**
 * The icon of a guild, or its initial when it has none.
 */
const props = defineProps<{
  guild: Pick<GuildEntry, 'name' | 'iconUrl'>
}>()

const initial = computed(() => props.guild.name.trim().charAt(0).toUpperCase())
</script>

<template>
  <img v-if="guild.iconUrl" :src="guild.iconUrl" alt="" class="size-10 shrink-0 rounded-full"/>
  <span v-else class="flex size-10 shrink-0 items-center justify-center rounded-full bg-(--bg-accent) font-semibold" aria-hidden="true">{{ initial }}</span>
</template>
