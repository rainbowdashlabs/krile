<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {KrileRepository, ProposalEntry} from '~/api/types'
import {proposalKindKey, proposalStatusKey} from '~/util/krile'

/**
 * The proposals to a repository on Krile for its owners, the oldest open ones first, and on request the latest closed
 * ones after them.
 */
definePageMeta({layout: 'owner'})
const {t, d} = useI18n()
const route = useRoute()

const repositoryId = computed(() => Number(route.params.repositoryId))
const base = computed(() => `/api/v1/krile/repositories/${repositoryId.value}`)
const closed = ref(false)

const {data: repository} = await useFetch<KrileRepository>(base)
const {data: proposals, pending, error} = await useFetch<ProposalEntry[]>(() => `${base.value}/proposals`, {
  query: computed(() => ({closed: closed.value})),
  default: () => [],
})

function author(proposal: ProposalEntry): string {
  return proposal.author?.name ?? proposal.authorId
}
</script>

<template>
  <ViewContent :title="t('proposals.review.title')" :subtitle="t('proposals.review.subtitle', {repository: repository?.identifier ?? ''})">
    <div class="mb-4">
      <ToggleSetting v-model="closed" :label="t('proposals.review.showClosed')" data-testid="proposal-show-closed"/>
    </div>
    <AsyncSection
      :loading="pending && proposals.length === 0"
      :error="error ? t('browse.loadFailed') : undefined"
      :empty="proposals.length === 0"
      :empty-message="t('proposals.review.empty')"
    >
      <ul class="space-y-3" data-testid="proposal-review-list">
        <li v-for="proposal in proposals" :key="proposal.id" class="rounded border border-(--border) p-4" data-testid="proposal-review-entry">
          <div class="flex flex-wrap items-start justify-between gap-3">
            <div class="space-y-1">
              <BaseLink :to="`/owner/krile/${repositoryId}/proposals/${proposal.id}`" class="font-medium text-(--link) hover:underline">
                {{ t(proposalKindKey(proposal.kind), {tag: proposal.tagId}) }}
              </BaseLink>
              <MutedText>
                {{ t('proposals.review.by', {name: author(proposal)}) }} · {{ d(new Date(proposal.created), {dateStyle: 'medium', timeStyle: 'short'}) }}
              </MutedText>
            </div>
            <PillBadge>{{ t(proposalStatusKey(proposal.status)) }}</PillBadge>
          </div>
        </li>
      </ul>
    </AsyncSection>
  </ViewContent>
</template>
