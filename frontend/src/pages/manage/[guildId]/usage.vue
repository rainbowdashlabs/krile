<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {refDebounced} from '@vueuse/core'
import type {GuildTagEntry, UsedTagEntry} from '~/api/types'

/**
 * The tags a guild uses most, and a search over its tag names and aliases. When two repositories hold a name,
 * the search marks the one `/tag` serves.
 */
definePageMeta({layout: 'manage'})
const {t, n} = useI18n()
const {guildId, guild} = await useManagedGuild()

const base = computed(() => `/api/v1/guilds/${guildId.value}`)
const {data: usage, pending, error} = await useFetch<UsedTagEntry[]>(() => `${base.value}/usage`, {default: () => []})

const search = ref('')
const query = refDebounced(search, 250)
const {data: found, pending: searching, error: searchError} = await useFetch<GuildTagEntry[]>(() => `${base.value}/tags`, {
  query: computed(() => ({search: query.value})),
  default: () => [],
})
</script>

<template>
  <ViewContent :title="guild?.name ?? t('manage.title')" :subtitle="t('manage.usage.subtitle')">
    <div class="grid gap-8 lg:grid-cols-2">
      <section class="space-y-3">
        <SubHeader>{{ t('manage.usage.top') }}</SubHeader>
        <AsyncSection :loading="pending" :error="error ? t('browse.loadFailed') : undefined" :empty="usage.length === 0" :empty-message="t('manage.usage.none')">
          <ol class="space-y-2" data-testid="usage">
            <li v-for="entry in usage" :key="`${entry.identifier}/${entry.tagId}`" class="flex items-baseline justify-between gap-3">
              <span class="min-w-0 truncate">
                <span class="font-medium">{{ entry.tag }}</span>
                <span class="ml-2 text-xs text-(--text-muted)">{{ entry.identifier }}</span>
              </span>
              <span class="text-sm text-(--text-muted)">{{ t('manage.usage.views', {views: n(entry.views)}) }}</span>
            </li>
          </ol>
        </AsyncSection>
      </section>
      <section class="space-y-3">
        <SubHeader>{{ t('manage.usage.search') }}</SubHeader>
        <SearchInput v-model="search" :placeholder="t('manage.usage.searchPlaceholder')" data-testid="tag-search"/>
        <AsyncSection :loading="searching" :error="searchError ? t('browse.loadFailed') : undefined" :empty="found.length === 0" :empty-message="t('manage.usage.noMatch')">
          <ul class="space-y-2" data-testid="tag-results">
            <li v-for="entry in found" :key="`${entry.name}/${entry.identifier}`" class="flex flex-wrap items-baseline gap-2">
              <span class="font-medium">{{ entry.name }}</span>
              <span v-if="entry.name !== entry.tag" class="text-xs text-(--text-muted)">{{ t('manage.usage.aliasOf', {tag: entry.tag}) }}</span>
              <span class="text-xs text-(--text-muted)">{{ entry.identifier }}</span>
              <SuccessBadge v-if="entry.served">{{ t('manage.usage.served') }}</SuccessBadge>
              <PillBadge v-else>{{ t('manage.usage.shadowed') }}</PillBadge>
            </li>
          </ul>
        </AsyncSection>
      </section>
    </div>
  </ViewContent>
</template>
