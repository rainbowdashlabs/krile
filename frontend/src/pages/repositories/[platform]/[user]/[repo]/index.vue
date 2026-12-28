<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {refDebounced} from '@vueuse/core'
import type {RepositoryDetail, TagEntry} from '~/api/types'
import {pageFailureStatus, plainText, previewText, repositoryTitle} from '~/util/browse'
import {proposalRoute} from '~/util/krile'

/**
 * A repository with its details, owners and tags. The page is addressed by the repository's identifier, listed in the
 * directory or not, so a link shared from Discord opens while an unlisted repository cannot be found by counting. A
 * private repository opens only for its owners; the backend treats it as unknown for everyone else. "Use on your
 * server" opens server management with the repository picked. A repository on Krile that takes proposals offers
 * to propose a new tag to its owners.
 */
const {t} = useI18n()
const identifier = useRepositoryAddress()

const {data: detail, error} = await useFetch<RepositoryDetail>('/api/v1/repository', {
  query: {identifier},
})
if (!detail.value) {
  throw createError({statusCode: pageFailureStatus(error.value?.statusCode), fatal: true})
}

const search = ref('')
const searched = refDebounced(search, 250)
const {data: tags, pending: tagsPending, error: tagsError} = await useFetch<TagEntry[]>('/api/v1/repository/tags', {
  query: computed(() => searched.value.trim() ? {identifier: identifier.value, search: searched.value.trim()} : {identifier: identifier.value}),
  default: () => [],
})

const repository = computed(() => detail.value?.repository)
const title = computed(() => repository.value ? repositoryTitle(repository.value) : '')
const description = computed(() => repository.value?.description
    ? previewText(plainText(repository.value.description))
    : t('repository.fallbackDescription', {name: title.value}))

useSeoMeta({
  description,
  ogTitle: title,
  ogDescription: description,
  ogType: 'website',
  robots: () => detail.value?.listed === false ? 'noindex' : undefined,
})
</script>

<template>
  <ViewContent :title="title" :subtitle="repository?.identifier">
    <div v-if="detail && repository" class="space-y-8">
      <BrowseRepositoryFacts :detail="detail"/>
      <section class="space-y-3">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <SectionHeader>{{ t('browse.tags') }}</SectionHeader>
          <AppLink v-if="detail.proposable" :href="proposalRoute(repository.identifier, 'CREATE')" :icon="['fas', 'plus']" data-testid="repository-propose">{{ t('repository.proposeTag') }}</AppLink>
        </div>
        <SearchInput v-model="search" :placeholder="t('repository.searchTags')" data-testid="repository-tag-search"/>
        <AsyncSection
            :loading="tagsPending && !tags.length"
            :error="tagsError ? t('browse.loadFailed') : ''"
            :empty="!tags.length"
            :empty-message="t('repository.noTags')"
            empty-compact
        >
          <div class="grid gap-3 sm:grid-cols-2" data-testid="repository-tag-list">
            <BrowseTagCard v-for="tag in tags" :key="tag.id" :tag="tag"/>
          </div>
        </AsyncSection>
      </section>
    </div>
  </ViewContent>
</template>
