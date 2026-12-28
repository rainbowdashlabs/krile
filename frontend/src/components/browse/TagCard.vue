<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {TagEntry} from '~/api/types'
import {repositoryTitle, tagRoute} from '~/util/browse'

/**
 * A tag in a list, leading to its page. The repository is named unless the list belongs to that repository.
 */
const props = defineProps<{
  tag: TagEntry
  showRepository?: boolean
}>()

const {t, n} = useI18n()
const repository = computed(() => repositoryTitle({name: props.tag.repositoryName, identifier: props.tag.identifier}))
</script>

<template>
  <NuxtLink
      :to="tagRoute(tag.identifier, tag.tagId)"
      class="rui-row-link block rounded-theme border border-(--border) bg-(--bg-accent) p-3 text-inherit no-underline transition-colors hover:border-primary hover:no-underline"
      data-testid="tag-card"
  >
    <div class="flex flex-wrap items-baseline justify-between gap-2">
      <SubHeader>{{ tag.tag }}</SubHeader>
      <span v-if="showRepository" class="text-xs text-(--text-muted)">{{ repository }}</span>
    </div>
    <div class="mt-2 flex flex-wrap items-center gap-2 text-xs text-(--text-muted)">
      <span v-if="tag.aliases.length">{{ t('browse.aliases') }}: {{ tag.aliases.join(', ') }}</span>
      <PillBadge v-for="category in tag.categories" :key="category">{{ category }}</PillBadge>
      <span :title="t('browse.views')" class="ml-auto"><AppIcon :icon="['fas', 'eye']" aria-hidden="true"/> {{ n(tag.views) }}</span>
    </div>
  </NuxtLink>
</template>
