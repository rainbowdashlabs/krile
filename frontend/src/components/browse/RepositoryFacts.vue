<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {RepositoryDetail} from '~/api/types'

/**
 * The facts of a repository: description, language and categories, its numbers, and the ways to use it, open its
 * source and join its community.
 */
const props = defineProps<{
  detail: RepositoryDetail
}>()

const {t, n, d} = useI18n()
const repository = computed(() => props.detail.repository)
const updated = computed(() => repository.value.updated
    ? d(new Date(repository.value.updated), {dateStyle: 'medium', timeZone: 'UTC'})
    : t('repository.never'))
</script>

<template>
  <section class="space-y-4">
    <p v-if="repository.description" data-testid="repository-description">{{ repository.description }}</p>
    <div class="flex flex-wrap gap-2">
      <PillBadge v-if="repository.language">{{ repository.language }}</PillBadge>
      <PillBadge v-for="category in repository.categories" :key="category">{{ category }}</PillBadge>
    </div>
    <dl class="grid gap-4 sm:grid-cols-3">
      <div>
        <DetailLabel>{{ t('browse.tags') }}</DetailLabel>
        <StatValue data-testid="repository-tags">{{ n(repository.tags) }}</StatValue>
      </div>
      <div>
        <DetailLabel>{{ t('browse.views') }}</DetailLabel>
        <StatValue>{{ n(repository.views) }}</StatValue>
      </div>
      <div>
        <DetailLabel>{{ t('repository.updated') }}</DetailLabel>
        <StatValue>{{ updated }}</StatValue>
      </div>
    </dl>
    <ButtonRow>
      <PrimaryButton :icon="['fas', 'server']" :to="{path: '/manage', query: {repository: repository.identifier}}" data-testid="use-repository">
        {{ t('repository.use') }}
      </PrimaryButton>
      <SecondaryButton :icon="['fas', 'code-branch']" :to="detail.link">
        {{ t('repository.source', {platform: detail.platform}) }}
      </SecondaryButton>
      <SecondaryButton v-if="detail.invite" :icon="['fas', 'users']" :to="detail.invite">
        {{ t('repository.community') }}
      </SecondaryButton>
    </ButtonRow>
    <div v-if="detail.owners.length" class="space-y-2">
      <DetailLabel>{{ t('repository.owners') }}</DetailLabel>
      <ul class="flex flex-wrap gap-4">
        <li v-for="owner in detail.owners" :key="owner.id" class="flex items-center gap-2" data-testid="repository-owner">
          <img :src="owner.avatarUrl" alt="" class="h-8 w-8 rounded-full"/>
          <span>{{ owner.name }}</span>
        </li>
      </ul>
    </div>
  </section>
</template>
