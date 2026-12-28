<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {RepositoryEntry} from '~/api/types'
import {repositoryRoute, repositoryTitle} from '~/util/browse'

/**
 * A repository in a list, leading to its page.
 */
const props = defineProps<{
  repository: RepositoryEntry
}>()

const {t, n} = useI18n()
const title = computed(() => repositoryTitle(props.repository))
</script>

<template>
  <NuxtLink
      :to="repositoryRoute(repository.identifier)"
      class="rui-row-link block rounded-theme border border-(--border) bg-(--bg-accent) p-4 text-inherit no-underline transition-colors hover:border-primary hover:no-underline"
      data-testid="repository-card"
  >
    <div class="flex flex-wrap items-baseline justify-between gap-2">
      <SubHeader>{{ title }}</SubHeader>
      <span class="text-xs text-(--text-muted)">{{ repository.identifier }}</span>
    </div>
    <p v-if="repository.description" class="mt-1 line-clamp-2 text-sm">{{ repository.description }}</p>
    <div class="mt-3 flex flex-wrap items-center gap-2 text-xs text-(--text-muted)">
      <PillBadge v-if="repository.language">{{ repository.language }}</PillBadge>
      <PillBadge v-for="category in repository.categories" :key="category">{{ category }}</PillBadge>
      <span class="ml-auto flex items-center gap-3">
        <span :title="t('browse.tags')"><AppIcon :icon="['fas', 'tag']" aria-hidden="true"/> {{ n(repository.tags) }}</span>
        <span :title="t('browse.views')"><AppIcon :icon="['fas', 'eye']" aria-hidden="true"/> {{ n(repository.views) }}</span>
      </span>
    </div>
  </NuxtLink>
</template>
