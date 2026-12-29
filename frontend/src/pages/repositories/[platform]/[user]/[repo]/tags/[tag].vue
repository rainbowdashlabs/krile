<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {TagDetail} from '~/api/types'
import {editorRoute, pageFailureStatus, plainText, previewText, repositoryRoute, repositoryTitle, tagImage, tagRoute} from '~/util/browse'
import {isKrileIdentifier, proposalRoute} from '~/util/krile'

/**
 * A tag as Krile posts it, with its aliases, categories, authors and related tags. A tag kept in git links to the file
 * it comes from, where it is edited, and opens in the tag editor. A tag of a repository on Krile that takes proposals
 * offers to propose a change or its deletion to the owners instead. Tags of an unlisted repository are kept out of
 * search engines like the repository.
 */
const {t, n, locale} = useI18n()
const route = useRoute()
const identifier = useRepositoryAddress()
const tagId = computed(() => String(route.params.tag ?? ''))

const {data: tag, error} = await useFetch<TagDetail>('/api/v1/repository/tag', {
  query: {identifier, tag: tagId, language: locale},
})
if (!tag.value) {
  throw createError({statusCode: pageFailureStatus(error.value?.statusCode), fatal: true})
}

const repository = computed(() => tag.value
    ? repositoryTitle({name: tag.value.repositoryName, identifier: tag.value.identifier})
    : '')
const image = computed(() => tag.value ? tagImage(tag.value) : null)
const title = computed(() => tag.value ? `${tag.value.tag} · ${repository.value}` : '')
const description = computed(() => {
  if (!tag.value) return ''
  if (tag.value.type === 'TEXT' && tag.value.pages[0]) return previewText(plainText(tag.value.pages[0]))
  return t('tag.fallbackDescription', {tag: tag.value.tag, repository: repository.value})
})

useSeoMeta({
  description,
  ogTitle: title,
  ogDescription: description,
  ogImage: () => image.value ?? undefined,
  ogType: 'article',
  robots: () => tag.value?.listed === false ? 'noindex' : undefined,
})
</script>

<template>
  <ViewContent :title="tag?.tag ?? ''" :subtitle="repository">
    <div v-if="tag" class="grid gap-8 lg:grid-cols-[2fr_1fr]">
      <BrowseTagPreview :key="tag.tagId" :type="tag.type" :pages="tag.pages" :image="image" :cards="tag.cards"/>
      <aside class="space-y-5 text-sm">
        <div class="flex flex-col gap-1">
          <DetailLabel>{{ t('tag.repository') }}</DetailLabel>
          <BaseLink :to="repositoryRoute(tag.identifier)" class="text-(--link) hover:underline" data-testid="tag-repository">{{ repository }}</BaseLink>
        </div>
        <div class="flex flex-col gap-1">
          <DetailLabel>{{ t('tag.id') }}</DetailLabel>
          <code>{{ tag.tagId }}</code>
        </div>
        <div v-if="tag.aliases.length" class="flex flex-col gap-1">
          <DetailLabel>{{ t('browse.aliases') }}</DetailLabel>
          <span data-testid="tag-aliases">{{ tag.aliases.join(', ') }}</span>
        </div>
        <div v-if="tag.categories.length" class="flex flex-col gap-1">
          <DetailLabel>{{ t('tag.categories') }}</DetailLabel>
          <div class="flex flex-wrap gap-2">
            <PillBadge v-for="category in tag.categories" :key="category">{{ category }}</PillBadge>
          </div>
        </div>
        <div v-if="tag.authors.length" class="flex flex-col gap-1">
          <DetailLabel>{{ t('tag.authors') }}</DetailLabel>
          <span>{{ tag.authors.join(', ') }}</span>
        </div>
        <div class="flex flex-col gap-1">
          <DetailLabel>{{ t('browse.views') }}</DetailLabel>
          <span>{{ n(tag.views) }}</span>
        </div>
        <div v-if="tag.related.length" class="flex flex-col gap-1">
          <DetailLabel>{{ t('tag.related') }}</DetailLabel>
          <ul class="space-y-1" data-testid="tag-related">
            <li v-for="related in tag.related" :key="related.tagId">
              <BaseLink :to="tagRoute(tag.identifier, related.tagId)" class="text-(--link) hover:underline">{{ related.tag }}</BaseLink>
            </li>
          </ul>
        </div>
        <ButtonRow v-if="tag.proposable">
          <SecondaryButton :icon="['fas', 'pen']" :to="proposalRoute(tag.identifier, 'UPDATE', tag.tagId)" data-testid="tag-propose">{{ t('tag.propose') }}</SecondaryButton>
          <SecondaryButton :to="proposalRoute(tag.identifier, 'DELETE', tag.tagId)" data-testid="tag-propose-delete">{{ t('tag.proposeDelete') }}</SecondaryButton>
        </ButtonRow>
        <ButtonRow v-else-if="!isKrileIdentifier(tag.identifier)">
          <SecondaryButton :icon="['fas', 'code-branch']" :to="tag.link" data-testid="tag-source">{{ t('tag.source') }}</SecondaryButton>
          <SecondaryButton :icon="['fas', 'pen']" :to="editorRoute(tag.identifier, tag.tagId)" data-testid="tag-open-editor">{{ t('tag.openEditor') }}</SecondaryButton>
        </ButtonRow>
      </aside>
    </div>
  </ViewContent>
</template>
